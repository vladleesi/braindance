// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.api.backendJson
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.test.fail
import kotlin.time.Instant

/** One request a tab sent, as the backend saw it. */
internal data class Sent(
    val tab: String,
    val method: String,
    val path: String,
    val authorization: String?,
)

/** Marks the coroutine that holds the cross-tab lock, so a request for a token made inside it is caught. */
private class HoldingTheLock : AbstractCoroutineContextElement(HoldingTheLock) {
    companion object Key : CoroutineContext.Key<HoldingTheLock>
}

/**
 * The cross-tab lock of one browser: every tab takes the same one, as with Web Locks. A coroutine that takes it again
 * while it holds it fails the test, since Web Locks are not reentrant and a refresh would wait for itself (T9).
 */
internal class OneAtATimeLock : RefreshLock {
    private val mutex = Mutex()

    /** Releasing takes a turn of the dispatcher, as the real lock's does: its release is an asynchronous promise. */
    var releaseTakesATurn = false

    override suspend fun <T> withLock(block: suspend () -> T): T {
        if (currentCoroutineContext()[HoldingTheLock.Key] != null) {
            fail("the cross-tab lock was taken again by its holder")
        }
        val result = mutex.withLock { withContext(HoldingTheLock()) { block() } }
        if (releaseTakesATurn) yield()
        return result
    }
}

/**
 * A browser that holds [flag], the shared signed-in flag every tab reads fresh, and the refresh cookie ([cookieUser]),
 * which the fake backend answers for. Tabs made by [tab] share both, and one [lock]. The backend rotates access tokens
 * as `tok-<account>-<n>`, so the log shows whose token a request carried without printing a real secret.
 */
internal class Browser(
    private val dispatcher: TestDispatcher,
) {
    var flag: String? = null
    var flagUnreadable = false
    var cookieUser: String? = null

    /** Whether a completed sign-in says the account is new. */
    var newUser = false

    /** Who the next completion of a sign-in is for, when it is not named by the request's address. */
    var signsInAs: String? = null
    val lock = OneAtATimeLock()
    val log = mutableListOf<Sent>()
    private var issued = 0

    /** While set, refreshes wait for it before they are answered. */
    var holdRefresh: CompletableDeferred<Unit>? = null

    /** While set, the logout waits for it before it is answered, which is also when it clears the cookie. */
    var holdLogout: CompletableDeferred<Unit>? = null

    /** How long the backend takes to answer a logout, in the test's own time. */
    var logoutDelay: kotlin.time.Duration = kotlin.time.Duration.ZERO

    /** The lock whose state [heldAtLogout] reports, once a test gives one. */
    var heldLock: HeldLock? = null

    /** Whether the cross-tab lock was held when each logout arrived, for a tab whose lock is a [HeldLock]. */
    val heldAtLogout = mutableListOf<Boolean>()

    /** The order in which logouts were answered and sign-ins arrived. */
    val order = mutableListOf<String>()

    /** The bodies of the logouts that were sent, and how many were answered. */
    val logoutBodies = mutableListOf<String?>()
    var logoutsAnswered = 0

    /** Whether the logout answers with a failure, as a backend that is down does. */
    var logoutFails = false

    /** Whether a provider's start answers with a failure, as a backend that is down does. */
    var startFails = false

    /** While set, a provider's start waits for it before the backend reads its cookie, like a request on the way. */
    var holdStart: CompletableDeferred<Unit>? = null

    /** While set, a sign-in waits for it before it is answered, which is also when it sets the cookie. */
    var holdSignIn: CompletableDeferred<Unit>? = null

    /** The accounts whose session a provider's start ended, as the backend does for the cookie the start carries. */
    val endedByStart = mutableListOf<String>()

    /** What the logout answers instead of 204 when set: 401 or 404 say the session is unknown or over. */
    var logoutStatus: HttpStatusCode? = null

    /** The marker of an unconfirmed sign-out, kept beside the flag as a browser keeps it. */
    var pendingSince: Long? = null

    /** The marker as each sign-in request found it when it arrived. */
    val markerSeenBySignIns = mutableListOf<Long?>()

    /** Whether sign-ins give a refresh token, as the apps' backend does and a browser's does not. */
    var refreshTokens = false

    /** While set, requests to `v1/me/...` wait for it, then are answered as a backend that refuses the token. */
    var holdMe: CompletableDeferred<Unit>? = null

    /** What `v1/me/...` answers while a token is accepted: any token is, unless this says what is current. */
    var meRefusesAll = false

    private val clockValue = Instant.fromEpochSeconds(1_800_000_000)
    val clock = FixedClock(clockValue)

    fun requests(
        path: String,
        tab: String? = null,
    ) = log.filter { it.path == path && (tab == null || it.tab == tab) }

    fun tab(
        name: String,
        attestation: ClientAttestation = ClientAttestation.None,
        store: TokenStore? = null,
        lock: RefreshLock? = null,
        analytics: Analytics = noAnalytics,
    ): Tab = Tab(this, name, dispatcher, attestation, store, lock, analytics)

    suspend fun MockRequestHandleScope.handle(
        tab: String,
        request: HttpRequestData,
    ): HttpResponseData {
        val path = request.url.encodedPath.trimStart('/')
        log += Sent(tab, request.method.value, path, request.headers[HttpHeaders.Authorization])
        return when {
            path == "v1/auth/refresh" -> {
                holdRefresh?.await()
                val user = cookieUser ?: return respondJson(error("unauthorized"), HttpStatusCode.Unauthorized)
                respondJson(tokens(user))
            }
            path == "v1/auth/logout" || path == "v1/auth/logout-all" -> {
                if (path == "v1/auth/logout") {
                    logoutBodies += (request.body as? TextContent)?.text
                    heldAtLogout += heldLock?.held == true
                }
                holdLogout?.await()
                kotlinx.coroutines.delay(logoutDelay)
                if (logoutFails) return respondJson(error("unavailable"), HttpStatusCode.ServiceUnavailable)
                logoutStatus?.let { return respondJson(error("gone"), it) }
                logoutsAnswered += 1
                order += "logout answered"
                cookieUser = null
                respondJson("{}", HttpStatusCode.NoContent)
            }
            path.startsWith("v1/auth/") && path.endsWith("/start") -> {
                order += "start"
                holdStart?.await()
                if (startFails) return respondJson(error("unavailable"), HttpStatusCode.ServiceUnavailable)
                // A start that carries a live cookie ends that session and clears the cookie, as logout does.
                cookieUser?.let {
                    endedByStart += it
                    cookieUser = null
                }
                respondJson("""{"authorization_url":"$PROVIDER_PAGE"}""")
            }
            path in SIGN_IN_ROUTES -> {
                markerSeenBySignIns += pendingSince
                order += "sign-in"
                holdSignIn?.await()
                val body = (request.body as? TextContent)?.text?.let { backendJson.parseToJsonElement(it).jsonObject }
                val user =
                    signsInAs ?: body
                        ?.get("email")
                        ?.jsonPrimitive
                        ?.contentOrNull
                        ?.substringBefore('@') ?: "ann"
                cookieUser = user
                respondJson(tokens(user))
            }
            path.startsWith("v1/me") -> {
                holdMe?.await()
                if (request.headers[HttpHeaders.Authorization] == null || meRefusesAll) {
                    respondJson(error("unauthorized"), HttpStatusCode.Unauthorized)
                } else {
                    respondJson("{}")
                }
            }
            else -> respondJson("{}")
        }
    }

    private fun tokens(user: String) =
        """{"access_token":"tok-$user-${++issued}","expires_in":900,"session_id":"s","user_id":"$user"""" +
            "$refreshField$newUserField}"

    private val refreshField get() = if (refreshTokens) ""","refresh_token":"refresh-$issued"""" else ""

    private val newUserField get() = if (newUser) ""","new_user":true""" else ""

    fun error(code: String) = """{"error":{"code":"$code","message":"m","request_id":"x"}}"""

    companion object {
        private val SIGN_IN_ROUTES =
            setOf("v1/auth/password", "v1/auth/email/verify", "v1/auth/passkey/verify", "v1/auth/mfa/verify")

        /** The page a provider's start answers with. */
        const val PROVIDER_PAGE = "https://accounts.google.com/o/oauth2/v2/auth?client_id=x&state=y"
    }
}

/** The signed-in flag as a tab's store sees it: written by a sign-in, read fresh, cleared only by its owner. */
internal class SharedFlagStore(
    private val browser: Browser,
) : TokenStore {
    var memory: StoredSession? = null
    val writes = mutableListOf<String>()

    override suspend fun read(): StoredSession? =
        memory ?: browser.flag?.let { StoredSession(it, null, null, 0) }
            ?: browser.pendingSince?.let { unconfirmedRevoke(null, it) }

    override suspend fun write(session: StoredSession) {
        if (session.revokeSince != null) {
            writes += "pending"
            memory = null
            browser.pendingSince = session.revokeSince
            return
        }
        writes += "write ${session.userId}"
        memory = session.copy(refreshToken = null)
        browser.flag = session.userId
        browser.pendingSince = null
    }

    override suspend fun clearPendingRevoke() {
        writes += "clear pending"
        browser.pendingSince = null
    }

    override suspend fun clear() {
        writes += "clear"
        memory = null
        browser.flag = null
    }

    override fun sharedAccount(): SharedAccount =
        when {
            browser.flagUnreadable -> SharedAccount.Unreadable
            browser.flag == null -> SharedAccount.None
            else -> SharedAccount.Named(checkNotNull(browser.flag))
        }

    override suspend fun update(session: StoredSession) {
        writes += "update ${session.userId}"
        memory = session.copy(refreshToken = null)
    }

    override suspend fun clearIfAccount(userId: String) {
        writes += "clear $userId"
        memory = null
        if (browser.flag == userId) browser.flag = null
    }
}

/** One tab: its own manager, store and client over the browser's shared flag, cookie and lock. */
internal class Tab(
    val browser: Browser,
    val name: String,
    dispatcher: TestDispatcher,
    attestation: ClientAttestation = ClientAttestation.None,
    own: TokenStore? = null,
    ownLock: RefreshLock? = null,
    analytics: Analytics = noAnalytics,
) {
    /** The page's store: the browser's flag as a store of its own, unless a test brings the real one. */
    val store: TokenStore = own ?: SharedFlagStore(browser)

    /** What the page was told, in order: the account the manager still published when each call came. */
    val events = mutableListOf<String>()
    val manager: SessionManager
    val client: HttpClient
    val repository: AuthRepository

    init {
        lateinit var made: SessionManager
        val http =
            mockBackendClient(
                dispatcher,
                auth = {
                    tokens = { made }
                    this.attestation = attestation
                },
            ) { request ->
                with(browser) { handle(name, request) }
            }
        val remote = AuthRemote(http)
        manager =
            SessionManager(
                remote,
                store,
                ownLock ?: browser.lock,
                browser.clock,
                onEnded = { events += "ended while ${made.state.value}" },
                onReplaced = { events += "replaced while ${made.state.value}" },
                retryDelay = { kotlin.time.Duration.ZERO },
                revokeScope = CoroutineScope(SupervisorJob() + dispatcher),
            ).also { made = it }
        client = http
        repository =
            AuthRepository(
                remote,
                manager,
                DeviceName { null },
                clock = browser.clock,
                analytics = analytics,
            )
    }
}

/** A cross-tab lock that says whether it is held, as the browser's Web Lock would hold it for a request on the wire. */
internal class HeldLock : RefreshLock {
    var held = false
        private set

    override suspend fun <T> withLock(block: suspend () -> T): T {
        held = true
        try {
            return block()
        } finally {
            held = false
        }
    }
}
