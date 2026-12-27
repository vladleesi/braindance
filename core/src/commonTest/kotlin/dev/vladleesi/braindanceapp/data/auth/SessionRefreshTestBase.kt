// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.data.api.backendJson
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The session manager against a fake backend that applies the refresh rule, for [SessionRefreshTest] and
 * [SessionRefreshFailureTest].
 */
abstract class SessionRefreshTestBase {
    protected val dispatcher = StandardTestDispatcher()
    protected val clock = FixedClock(Instant.fromEpochSeconds(1_800_000_000))
    protected val store = MemoryTokenStore()

    /**
     * A backend that applies the refresh rule of backend 0.25.0 (`decideRetry` in its RefreshRetry.kt). A live token
     * rotates. A replaced token is served again only with the same retry key, a higher attempt, within 30 seconds of
     * its first rotation, and while the token that replaced it is unused and in the same session. An attempt no newer
     * than the last one served answers 409 and changes nothing, and anything else ends the whole session (reuse).
     * With [retries] off it is backend 0.24.0, which ignores the retry fields.
     *
     * Refresh tokens rotate "r1" → "r2" → … with the access tokens "a2", "a3", …, and /v1/me accepts only
     * [validToken]. Time is the test scheduler's.
     */
    protected inner class FakeBackend(
        private val retries: Boolean = true,
    ) {
        var validToken = "a1"
        var refreshes = 0

        /**
         * Answers refresh number n (from 1) instead of the rule, changing nothing, when it returns an answer. It may
         * suspend for ever, which the client sees as a timeout.
         */
        var refreshAnswer: (suspend MockRequestHandleScope.(Int) -> HttpResponseData?)? = null

        /** Runs after the rule changed the backend and before refresh number n is answered, to delay or drop it. */
        var afterCommit: (suspend (Int) -> Unit)? = null

        /** Whether refresh number n, once the rule has changed the backend, is answered with a body nobody can read. */
        var unreadable: (Int) -> Boolean = { false }

        /**
         * While true, refreshes wait unprocessed, as on a backend that is starting. [processHeld] then applies the rule
         * to each in arrival order, including those whose client has given up, as a backend that still runs them does.
         */
        var holding = false
        private val held = mutableListOf<Pair<JsonObject, CompletableDeferred<Answer>>>()
        val requests = mutableListOf<HttpRequestData>()
        val refreshBodies = mutableListOf<JsonObject>()
        val refreshSentAt = mutableListOf<Long>()
        var reuseDetected = 0
        private val rows = mutableMapOf("r1" to Row(family = 1))
        private var issued = 1

        val liveTokens: Set<String> get() = rows.filterValues { it.revokedAt == null }.keys
        val keys: List<String?> get() = refreshBodies.map { it["retry_key"]?.jsonPrimitive?.contentOrNull }
        val attempts: List<Int?> get() = refreshBodies.map { it["retry_attempt"]?.jsonPrimitive?.intOrNull }

        suspend fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
            requests += request
            val path = request.url.encodedPath
            return when {
                path == "/v1/auth/refresh" -> refresh(request)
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

        private suspend fun MockRequestHandleScope.refresh(request: HttpRequestData): HttpResponseData {
            val number = ++refreshes
            val body = backendJson.parseToJsonElement((request.body as TextContent).text).jsonObject
            refreshBodies += body
            refreshSentAt += now()
            refreshAnswer?.invoke(this, number)?.let { return it }
            val answer =
                if (holding) {
                    CompletableDeferred<Answer>().also { held += body to it }.await()
                } else {
                    decide(body)
                }
            afterCommit?.invoke(number)
            if (unreadable(number)) return respondJson("""{"access_token":""")
            return when (answer) {
                is Answer.Tokens ->
                    respondJson(tokens("a" + answer.refresh.removePrefix("r"), refresh = answer.refresh))
                Answer.Refused -> respondJson(error("unauthorized"), HttpStatusCode.Unauthorized)
                Answer.Superseded -> respondJson(error("refresh_superseded"), HttpStatusCode.Conflict)
                Answer.BadRequest -> respondJson(error("bad_request"), HttpStatusCode.BadRequest)
            }
        }

        fun processHeld() {
            holding = false
            held.forEach { (body, answer) -> answer.complete(decide(body)) }
            held.clear()
        }

        private fun decide(body: JsonObject): Answer {
            val token = body["refresh_token"]?.jsonPrimitive?.contentOrNull
            val key = body["retry_key"]?.jsonPrimitive?.contentOrNull
            val attempt = body["retry_attempt"]?.jsonPrimitive?.intOrNull
            if (retries && !validRetry(key, attempt)) return Answer.BadRequest
            val row = token?.let(rows::get) ?: return Answer.Refused
            val revokedAt = row.revokedAt ?: return Answer.Tokens(rotate(row, key.takeIf { retries }, attempt))
            val successor = row.successor?.let(rows::get)
            return when {
                !retries || key == null || attempt == null -> reuse(row)
                row.successor == null || row.key != key -> reuse(row)
                attempt <= checkNotNull(row.attempt) -> Answer.Superseded
                now() >= revokedAt + RETRY_WINDOW_MILLIS -> reuse(row)
                successor == null || successor.revokedAt != null || successor.family != row.family -> reuse(row)
                else -> {
                    successor.revokedAt = now()
                    val next = issue(row.family)
                    row.successor = next
                    row.attempt = attempt
                    Answer.Tokens(next)
                }
            }
        }

        /** Both retry fields or neither, as the backend requires; a key in its format and an attempt from 1. */
        private fun validRetry(
            key: String?,
            attempt: Int?,
        ): Boolean =
            when {
                key == null && attempt == null -> true
                key == null || attempt == null -> false
                else -> attempt >= 1 && RETRY_KEY.matches(key)
            }

        private fun rotate(
            row: Row,
            key: String?,
            attempt: Int?,
        ): String {
            val next = issue(row.family)
            row.revokedAt = now()
            row.successor = next
            if (key != null && attempt != null) {
                row.key = key
                row.attempt = attempt
            }
            return next
        }

        private fun issue(family: Int): String {
            issued++
            rows["r$issued"] = Row(family)
            validToken = "a$issued"
            return "r$issued"
        }

        private fun reuse(row: Row): Answer {
            reuseDetected++
            rows.values.filter { it.family == row.family && it.revokedAt == null }.forEach { it.revokedAt = now() }
            return Answer.Refused
        }
    }

    private class Row(
        val family: Int,
    ) {
        var revokedAt: Long? = null
        var successor: String? = null
        var key: String? = null
        var attempt: Int? = null
    }

    private sealed interface Answer {
        data class Tokens(
            val refresh: String,
        ) : Answer

        data object Refused : Answer

        data object Superseded : Answer

        data object BadRequest : Answer
    }

    protected fun now(): Long = dispatcher.scheduler.currentTime

    /** The manager and remote against [backend]. Retries wait a fixed [retryDelay] unless a test passes its own. */
    protected fun setUp(
        backend: FakeBackend,
        tokenStore: TokenStore = store,
        retryDelay: () -> Duration = { FIXED_DELAY },
        onEnded: () -> Unit = {},
        refreshLock: RefreshLock = RefreshLock.None,
        onReplaced: () -> Unit = {},
    ): Pair<SessionManager, AuthRemote> {
        lateinit var manager: SessionManager
        val client = mockBackendClient(dispatcher, auth = { tokens = { manager } }) { with(backend) { handle(it) } }
        val remote = AuthRemote(client)
        manager =
            SessionManager(
                remote,
                tokenStore,
                refreshLock,
                clock,
                onEnded = onEnded,
                retryDelay = retryDelay,
                onReplaced = onReplaced,
            )
        return manager to remote
    }

    protected suspend fun signIn(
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

    /** Lets the access token expire, so the next use refreshes. */
    protected fun expire() {
        clock.now = clock.now + 15.minutes
    }

    /** One scripted refresh answer, or null to let the backend's rule answer. */
    protected suspend fun MockRequestHandleScope.scripted(step: String?): HttpResponseData? =
        when (step) {
            "503" -> respondJson("{}", HttpStatusCode.ServiceUnavailable)
            "409" -> respondJson(error("refresh_superseded"), HttpStatusCode.Conflict)
            "timeout" -> awaitCancellation()
            else -> null
        }

    protected fun MockRequestHandleScope.respondJson(
        json: String,
        status: HttpStatusCode,
        header: Pair<String, String>,
    ): HttpResponseData =
        respond(
            json,
            status,
            headersOf(
                HttpHeaders.ContentType to listOf("application/json"),
                header.first to listOf(header.second),
            ),
        )

    private fun tokens(
        access: String,
        refresh: String,
    ) = """{"access_token":"$access","expires_in":900,"refresh_token":"$refresh","session_id":"s","user_id":"u"}"""

    protected fun error(code: String) = """{"error":{"code":"$code","message":"m","request_id":"x"}}"""

    private companion object {
        // The backend's rule for keys (RefreshRetry.KEY) and its window.
        val RETRY_KEY = Regex("^[A-Za-z0-9_-]{32,128}$")
        const val RETRY_WINDOW_MILLIS = 30_000L
        val FIXED_DELAY = 500.milliseconds
    }
}
