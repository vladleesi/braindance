// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.api.clients.BackendClient
import dev.vladleesi.braindanceapp.data.auth.BrowserTokenStore
import dev.vladleesi.braindanceapp.data.auth.CredentialPolicy
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import dev.vladleesi.braindanceapp.data.auth.RefreshLock
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.SignedInMarker
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.navigation.BrowserReturnPath
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.browser.window
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.core.Koin
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest

internal const val TEST_API = "https://backend.test"
internal const val TEST_WEB = "https://app.test"

/**
 * Runs the facade on one test scheduler: view models on `Dispatchers.Main` and the mock backend share it, so tests
 * order work with `runCurrent()` and `advanceTimeBy()` instead of real waits. Browser storage starts and ends empty.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal abstract class FacadeTest {
    protected val dispatcher: TestDispatcher = StandardTestDispatcher()

    /** Every request the backend received, as `METHOD path?query`. */
    protected val requests = mutableListOf<String>()

    private val opened = mutableListOf<() -> Unit>()

    @BeforeTest
    fun setUpFacade() {
        Dispatchers.setMain(dispatcher)
        window.localStorage.clear()
        window.sessionStorage.clear()
    }

    @AfterTest
    fun tearDownFacade() {
        disposeOpened()
        Dispatchers.resetMain()
        window.localStorage.clear()
        window.sessionStorage.clear()
    }

    /**
     * Runs [block] on the test scheduler and disposes what it opened before the scheduler drains: holders whose views
     * follow the clock, such as events, would otherwise keep it busy for ever.
     */
    protected fun runFacadeTest(block: suspend TestScope.() -> Unit): TestResult =
        runTest(dispatcher) {
            try {
                block()
            } finally {
                disposeOpened()
            }
        }

    private fun disposeOpened() {
        opened.forEach { it() }
        opened.clear()
    }

    private var appKoin: Koin? = null

    /**
     * Signs [userId] in on the page's session manager without the sign-in screen, as another sign-in the page was not
     * told about would. The screen refuses one while an account is signed in (one account per browser), so only the
     * manager can say what a later sign-in does to what the page holds.
     */
    protected suspend fun takeOver(userId: String) {
        val tokens = TokenResponse(accessToken = "a", expiresIn = 900, sessionId = "s", userId = userId)
        checkNotNull(appKoin) { "the page has not started its client yet" }.get<SessionManager>().signedIn(tokens)
    }

    /** Disposes [dispose] at the end of the test, so no holder outlives it. */
    protected fun <T> T.alsoDisposeLater(dispose: T.() -> Unit): T = also { opened += { it.dispose() } }

    protected fun app(
        credentials: PlatformCredentials = FakeCredentials(),
        browserReturn: BrowserAuthReturn? = null,
        restored: PageRestore = PageRestore(),
        signedInMarker: () -> SignedInMarker = BrowserTokenStore::signedInMarker,
        extraModules: List<Module> = emptyList(),
        config: WebConfig = testConfig(),
        restoreNow: Boolean = true,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): BraindanceWeb {
        val services =
            WebServices(
                credentials = credentials,
                returnPath = BrowserReturnPath(),
                onPageRestored = restored::listen,
                signedInMarker = signedInMarker,
                pageOrigin = TEST_WEB,
            )
        val engine =
            MockEngine(
                MockEngineConfig().apply {
                    dispatcher = this@FacadeTest.dispatcher
                    addHandler { request ->
                        requests += request.method.value + " " + request.url.encodedPathAndQuery
                        handler(request)
                    }
                },
            )
        val client =
            module {
                // The browser's Web Locks settle in real time, which the test scheduler never reaches.
                single<RefreshLock> { RefreshLock.None }
                single<HttpClient> {
                    val koin = getKoin()
                    appKoin = koin
                    val credentialPolicy = get<CredentialPolicy>()
                    BackendClient.build(debugHttpLogging = false, baseUrl = TEST_API, engine = engine) {
                        tokens = { koin.get<SessionManager>() }
                        this.credentials = credentialPolicy
                    }
                }
            }
        val app = createBraindance(config, services, browserReturn, overrides = listOf(client) + extraModules)
        // The stored session is read as the app starts. A sign-in screen waits for that read and takes no command
        // before it, so a test that opens the screen at once finds the session known, as a person does.
        if (restoreNow) dispatcher.scheduler.runCurrent()
        return app.alsoDisposeLater { close() }
    }

    protected fun testConfig(
        apiBaseUrl: String = TEST_API,
        webOrigin: String = TEST_WEB,
    ) = WebConfig(
        apiBaseUrl = apiBaseUrl,
        webOrigin = webOrigin,
        staging = true,
        appVersion = "0.39.0",
        sourceCommit = "abc123",
        debug = false,
    )

    /** The number of requests whose path starts with [path]. */
    protected fun requestsTo(path: String): Int = requests.count { it.substringAfter(' ').startsWith(path) }
}

internal fun MockRequestHandleScope.json(
    body: String,
    status: HttpStatusCode = HttpStatusCode.OK,
): HttpResponseData = respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

internal fun MockRequestHandleScope.failure(status: HttpStatusCode = HttpStatusCode.InternalServerError) =
    respond("", status)

/** The browser's back and forward cache, which tests trigger. */
internal class PageRestore {
    private val listeners = mutableListOf<() -> Unit>()

    val listening: Int get() = listeners.size

    fun listen(listener: () -> Unit): () -> Unit {
        listeners += listener
        return { listeners.remove(listener) }
    }

    fun restore() = listeners.toList().forEach { it() }
}

/** A browser with passkeys and Google's redirect, where nothing ever leaves the page. */
internal class FakeCredentials(
    override val supportsPasskeys: Boolean = true,
) : PlatformCredentials {
    override val nativeProviders: Set<NativeProvider> = emptySet()
    override val redirectProviders: Set<NativeProvider> = setOf(NativeProvider.Google)

    /** Every address the page was sent to. */
    val redirects = mutableListOf<String>()

    override suspend fun credential(
        provider: NativeProvider,
        nonce: String,
    ): ProviderCredential = error("Browsers sign in through a redirect")

    override suspend fun getPasskey(optionsJson: String): String = """{"id":"credential"}"""

    override suspend fun createPasskey(optionsJson: String): String = """{"id":"credential"}"""

    override fun redirect(url: String) {
        redirects += url
    }
}
