// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class SessionRefreshTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FixedClock(Instant.fromEpochSeconds(1_800_000_000))
    private val store = MemoryTokenStore()

    /** A backend that accepts only [validToken] on /v1/me and rotates refresh tokens "r1" → "r2" → … */
    private inner class FakeBackend {
        var validToken = "a1"
        var refreshes = 0
        var refreshAnswer: (MockRequestHandleScope.() -> HttpResponseData)? = null
        val requests = mutableListOf<HttpRequestData>()

        fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
            requests += request
            val path = request.url.encodedPath
            return when {
                path == "/v1/auth/refresh" -> {
                    refreshes++
                    refreshAnswer?.invoke(this) ?: run {
                        validToken = "a${refreshes + 1}"
                        respondJson(tokens(validToken, refresh = "r${refreshes + 1}"))
                    }
                }
                path == "/v1/me/mfa/totp" ->
                    respondJson(error("second_factor_required"), HttpStatusCode.Unauthorized)
                path.startsWith("/v1/me") ->
                    if (request.headers[HttpHeaders.Authorization] == "Bearer $validToken") {
                        respondJson("[]")
                    } else {
                        respondJson(error("unauthorized"), HttpStatusCode.Unauthorized)
                    }
                else -> respondJson("[]")
            }
        }
    }

    private fun setUp(backend: FakeBackend): Pair<SessionManager, AuthRemote> {
        lateinit var manager: SessionManager
        val client = mockBackendClient(dispatcher, auth = { tokens = { manager } }) { with(backend) { handle(it) } }
        val remote = AuthRemote(client)
        manager = SessionManager(remote, store, clock = clock)
        return manager to remote
    }

    private suspend fun signIn(
        manager: SessionManager,
        accessToken: String = "a1",
    ) {
        manager.signedIn(
            TokenResponse(
                accessToken = accessToken,
                expiresIn = 900,
                refreshToken = "r1",
                sessionId = "s",
                userId = "u",
            ),
        )
    }

    @Test
    fun parallelRejectionsShareOneRefresh() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, remote) = setUp(backend)
            signIn(manager, accessToken = "stale")

            (1..5).map { async { remote.sessions() } }.awaitAll()

            assertEquals(1, backend.refreshes, "one refresh for five rejected requests")
            assertEquals("r2", store.session?.refreshToken)
            assertEquals("a2", manager.accessToken())
        }

    @Test
    fun anExpiringTokenIsRefreshedBeforeSending() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, remote) = setUp(backend)
            signIn(manager)
            clock.now = clock.now + 15.minutes

            remote.sessions()

            assertEquals(1, backend.refreshes)
            assertEquals(1, backend.requests.count { it.url.encodedPath == "/v1/me/sessions" }, "no rejected attempt")
        }

    @Test
    fun aRefusedRefreshSignsOut() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply {
                    refreshAnswer =
                        { respondJson(error("unauthorized"), HttpStatusCode.Unauthorized) }
                }
            val (manager, remote) = setUp(backend)
            signIn(manager, accessToken = "stale")

            val failure = assertFailsWith<AuthException> { remote.sessions() }

            assertEquals(AuthProblem.SessionEnded, failure.problem)
            assertEquals(AuthState.SignedOut, manager.state.value)
            assertNull(store.session, "tokens erased from the device")
        }

    @Test
    fun aNetworkFailureKeepsTheSessionAndIsNotRetried() =
        runTest(dispatcher) {
            val backend =
                FakeBackend().apply { refreshAnswer = { respondJson("{}", HttpStatusCode.ServiceUnavailable) } }
            val (manager, remote) = setUp(backend)
            signIn(manager)
            clock.now = clock.now + 15.minutes

            val failure = assertFailsWith<AuthException> { remote.sessions() }

            assertEquals(AuthProblem.Unavailable, failure.problem)
            assertEquals(1, backend.refreshes, "a refresh is never retried: a second use would look like theft")
            assertIs<AuthState.SignedIn>(manager.state.value)
            assertEquals("r1", store.session?.refreshToken)
        }

    @Test
    fun aStepUpDemandIsNotARefresh() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, remote) = setUp(backend)
            signIn(manager)

            val failure = assertFailsWith<AuthException> { remote.totpSetup() }

            assertEquals(AuthProblem.StepUpRequired(withAuthenticator = true), failure.problem)
            assertEquals(0, backend.refreshes)
        }

    @Test
    fun onlyAccountRoutesCarryTheToken() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, remote) = setUp(backend)
            signIn(manager)

            remote.sessions()
            val client = mockBackendClient(dispatcher, auth = { tokens = { manager } }) { with(backend) { handle(it) } }
            client.get("v1/games/trending")

            val game = backend.requests.single { it.url.encodedPath == "/v1/games/trending" }
            assertNull(game.headers[HttpHeaders.Authorization], "game reads stay cacheable at the edge")
            val account = backend.requests.single { it.url.encodedPath == "/v1/me/sessions" }
            assertEquals("Bearer a1", account.headers[HttpHeaders.Authorization])
        }

    @Test
    fun appsSendTheRefreshTokenInTheBody() =
        runTest(dispatcher) {
            val backend = FakeBackend()
            val (manager, _) = setUp(backend)
            signIn(manager, accessToken = "stale")
            clock.now = clock.now + 15.minutes

            manager.accessToken()

            val refresh = backend.requests.single { it.url.encodedPath == "/v1/auth/refresh" }
            assertEquals("""{"refresh_token":"r1"}""", (refresh.body as TextContent).text)
            assertEquals("braindance", refresh.headers["X-Requested-With"])
        }

    @Test
    fun aStoredSessionIsRestoredAtStart() =
        runTest(dispatcher) {
            store.session = StoredSession("u", "r1", "a1", clock.now.epochSeconds + 600)
            val (manager, _) = setUp(FakeBackend())

            manager.restore()

            assertEquals(AuthState.SignedIn("u"), manager.state.value)
            assertEquals("a1", manager.accessToken())
        }

    @Test
    fun aFetchFailureThatIsNotAnExceptionIsANetworkProblem() =
        runTest(dispatcher) {
            // The browser engine reports a failed fetch as a JsError: a Throwable, not an Exception.
            val client = mockBackendClient(dispatcher) { throw NotAnException() }
            val repository =
                AuthRepository(
                    AuthRemote(client),
                    SessionManager(AuthRemote(client), store, clock = clock),
                    DeviceName { null },
                )

            assertEquals(AuthResult.Failure(AuthProblem.Network), repository.passwordSignIn("a@example.com", "p"))
        }

    private class NotAnException : Throwable("fetch failed")

    private fun tokens(
        access: String,
        refresh: String,
    ) = """{"access_token":"$access","expires_in":900,"refresh_token":"$refresh","session_id":"s","user_id":"u"}"""

    private fun error(code: String) = """{"error":{"code":"$code","message":"m","request_id":"x"}}"""
}

class MemoryTokenStore : TokenStore {
    var session: StoredSession? = null

    override suspend fun read() = session

    override suspend fun write(session: StoredSession) {
        this.session = session
    }

    override suspend fun clear() {
        session = null
    }
}

class FixedClock(
    var now: Instant,
) : Clock {
    override fun now(): Instant = now
}

class UserAgentTest {
    @Test
    fun browsersAreNamedWithoutVersions() {
        val mac =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/158.0.0.0 Safari/537.36"
        val iphone =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) " +
                "Version/18.0 Mobile/15E148 Safari/604.1"
        val edge =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0"
        assertEquals("Chrome on macOS", describeUserAgent(mac))
        assertEquals("Safari on iOS", describeUserAgent(iphone))
        assertEquals("Edge on Windows", describeUserAgent(edge))
        assertNull(describeUserAgent("curl/8.0"))
    }
}
