// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.OneAtATimeLock
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.profile.ProfileRemote
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.io.IOException
import kotlin.time.Instant

/** One request as the backend saw it. */
internal class SeenRequest(
    val method: String,
    val path: String,
    val body: String?,
    val authorization: String?,
    /** The whole address, query included. */
    val address: String = "",
) {
    override fun toString() = "$method $path"
}

/**
 * The backend as a sign-up needs it: the start and the verify of an email sign-up, the player's own profile, and the
 * sign-in routes of the other methods. A test sets what each route answers, may hold an answer back with a gate, and
 * reads what came in. Names in [taken] answer 409 `handle_taken` like the real one, and a change that is applied but
 * whose answer is lost is [lostPatchAnswers].
 */
internal class SignUpBackend(
    dispatcher: TestDispatcher,
    val store: MemoryTokenStore = MemoryTokenStore(),
) {
    val requests = mutableListOf<SeenRequest>()
    val analytics = RecordingAnalytics()

    var startStatus = HttpStatusCode.OK
    var startFails = false

    /** The account the next verify signs in, and whether it says the account is new: null leaves `new_user` out. */
    var verifyUser = "u1"
    var verifyNewUser: Boolean? = true
    var verifyAnswer: (() -> Pair<HttpStatusCode, String>)? = null
    var verifyLost = false
    var verifyGate: CompletableDeferred<Unit>? = null

    /** What the profile is, as stored. A change that works sets [handle]. */
    var handle: String? = null
    var displayName: String? = null
    val taken = mutableSetOf<String>()

    /** What the next changes answer, one each, before the normal answer. A null entry is the normal answer. */
    val patchAnswers = ArrayDeque<Pair<HttpStatusCode, String>?>()
    var patchGate: CompletableDeferred<Unit>? = null
    var getGate: CompletableDeferred<Unit>? = null
    var getAnswer: Pair<HttpStatusCode, String>? = null
    var getLost = false

    /** How many answers to a change are lost on the way, though the change is applied: the client sends it again. */
    var lostPatchAnswers = 0

    /** What `/v1/me` answers. The default is an answer of API 0.26.0, which has no profile fields. */
    var me = ME_0_26

    val session: SessionManager
    val repository: AuthRepository
    val profiles: ProfileRepository

    init {
        lateinit var made: SessionManager
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { made } }) { request ->
                requests += request.seen()
                answer(request)
            }
        val remote = AuthRemote(client)
        made = SessionManager(remote, store, OneAtATimeLock(), clock = FixedClock(Instant.fromEpochSeconds(NOW)))
        session = made
        repository = AuthRepository(remote, session, DeviceName { null }, analytics = analytics)
        profiles = ProfileRepository(ProfileRemote(client))
    }

    private fun HttpRequestData.seen(): SeenRequest =
        SeenRequest(method.value, url.encodedPath, text(), headers[HttpHeaders.Authorization], url.toString())

    private suspend fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
        val path = request.url.encodedPath
        return when {
            path == "/v1/auth/email/sign-up" -> {
                if (startFails) throw IOException("offline")
                json(SENT, startStatus)
            }
            path == "/v1/auth/email/verify" -> {
                verifyGate?.await()
                if (verifyLost) throw IOException("offline")
                verifyAnswer?.invoke()?.let { json(it.second, it.first) } ?: json(tokens())
            }
            path == "/v1/auth/password" || path == "/v1/auth/google/token" -> json(tokens())
            path == "/v1/auth/nonce" -> json("""{"nonce":"n","expires_in":300}""")
            path == "/v1/auth/logout" -> respond("", HttpStatusCode.NoContent)
            // A refresh finds the session over, as it does after a 401 on a request that carried its token.
            path == "/v1/auth/refresh" -> json(error("unauthorized"), HttpStatusCode.Unauthorized)
            path == "/v1/me" -> json(me)
            path == "/v1/me/sessions" || path == "/v1/me/passkeys" -> json("[]")
            path == "/v1/me/profile" && request.method.value == "PATCH" -> change(request)
            path == "/v1/me/profile" -> {
                getGate?.await()
                if (getLost) throw IOException("offline")
                getAnswer?.let { json(it.second, it.first) } ?: json(own())
            }
            else -> json(error("not_found"), HttpStatusCode.NotFound)
        }
    }

    /** A change of the profile: the next scripted answer, else what the backend does with the handle. */
    private suspend fun MockRequestHandleScope.change(request: HttpRequestData): HttpResponseData {
        patchGate?.await()
        patchAnswers.removeFirstOrNull()?.let { return json(it.second, it.first) }
        // Like the real one: without a token there is no account to change.
        if (request.headers[HttpHeaders.Authorization] == null) {
            return json(error("unauthorized"), HttpStatusCode.Unauthorized)
        }
        val wanted = HANDLE.find(request.text().orEmpty())?.groupValues?.get(1)
        if (wanted != null && wanted.lowercase() in taken) return json(error("handle_taken"), HttpStatusCode.Conflict)
        if (wanted != null) handle = wanted
        if (lostPatchAnswers > 0) {
            lostPatchAnswers -= 1
            throw IOException("offline")
        }
        return json(own())
    }

    private fun MockRequestHandleScope.json(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): HttpResponseData = respond(body, status, headersOf(HttpHeaders.ContentType to listOf("application/json")))

    /** The bodies of the requests to [path], in order. */
    fun bodies(path: String) = requests.filter { it.path == path }.map { it.body }

    fun count(
        path: String,
        method: String? = null,
    ) = requests.count { it.path == path && (method == null || it.method == method) }

    /** The requests that touch the profile. */
    val profileRequests get() = requests.filter { it.path == "/v1/me/profile" }

    val patches get() = requests.filter { it.path == "/v1/me/profile" && it.method == "PATCH" }

    private fun HttpRequestData.text(): String? = (body as? TextContent)?.text

    private fun tokens(): String {
        val newUser = verifyNewUser?.let { ""","new_user":$it""" }.orEmpty()
        return """{"access_token":"tok-$verifyUser","expires_in":900,"session_id":"s",""" +
            """"user_id":"$verifyUser"$newUser}"""
    }

    private fun own() =
        """{"handle":${handle.quoted()},"display_name":${displayName.quoted()},"bio":null,"public_profile":false,""" +
            """"show_games":false,"show_wishlist":false,"hidden":false}"""

    private fun String?.quoted() = this?.let { "\"$it\"" } ?: "null"

    companion object {
        private val HANDLE = Regex("\"handle\":\"([^\"]*)\"")
        const val NOW = 1_800_000_000L
        const val SENT = """{"status":"sent","expires_in":600}"""
        const val ME_0_26 =
            """{"id":"u1","display_name":null,"avatar_url":null,"created_at":"2026-12-01T00:00:00Z",""" +
                """"identities":[],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}"""

        fun error(code: String) = """{"error":{"code":"$code","message":"m","request_id":"r"}}"""
    }
}
