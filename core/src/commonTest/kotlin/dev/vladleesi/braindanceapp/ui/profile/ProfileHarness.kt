// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.StoredSession
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.data.profile.ProfileRemote
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestDispatcher
import kotlin.time.Instant

/**
 * The backend as the profile screens' tests need it: the player's own settings, a public profile with games, and the
 * requests that came in. A test sets what each route answers, and may hold an answer back with a gate.
 */
internal class ProfileHarness(
    dispatcher: TestDispatcher,
    signedIn: Boolean = true,
    /** The session store, which a test may make refuse writes. */
    val store: MemoryTokenStore = MemoryTokenStore(),
) {
    val requests = mutableListOf<HttpRequestData>()

    /** What `/v1/me/profile` is, as the backend stores it. A PATCH changes it the way the backend would. */
    var mine = OwnState()

    /** What `/v1/me` answers. A save does not change it: the account answers the name it had when it was read. */
    var me = ME

    /** Answers by path. A route without one answers 404. */
    val answers = mutableMapOf<String, (HttpRequestData) -> Pair<HttpStatusCode, String>>()

    /** A gate for the next PATCH: it waits until the test completes it. */
    var patchGate: CompletableDeferred<Unit>? = null
    var patchStatus: HttpStatusCode = HttpStatusCode.OK
    var patchCode: String? = null
    var getMineStatus: HttpStatusCode = HttpStatusCode.OK

    /** A gate for the GETs of the own settings: they wait until the test completes it. */
    var getGate: CompletableDeferred<Unit>? = null

    /** A gate for the answers of public profiles: one that is already decided waits until the test completes it. */
    var profileGate: CompletableDeferred<Unit>? = null

    private lateinit var session: SessionManager

    val auth: AuthRepository
    val profiles: ProfileRepository

    init {
        val cache = AccountCache()
        val client =
            mockBackendClient(dispatcher, auth = { this.tokens = { session } }) { request ->
                requests += request
                val path = request.url.encodedPath
                val json = headersOf(HttpHeaders.ContentType to listOf("application/json"))
                when {
                    path == "/v1/me" -> respond(me, HttpStatusCode.OK, json)
                    path == "/v1/me/sessions" || path == "/v1/me/passkeys" -> respond("[]", HttpStatusCode.OK, json)
                    path == "/v1/auth/logout" -> respond("", HttpStatusCode.NoContent)
                    path == "/v1/me/profile" && request.method.value == "PATCH" -> {
                        patchGate?.await()
                        val body = (request.body as TextContent).text
                        if (patchStatus != HttpStatusCode.OK) {
                            respond(error(patchCode), patchStatus, json)
                        } else {
                            mine = mine.apply(body)
                            respond(mine.json(), HttpStatusCode.OK, json)
                        }
                    }
                    path == "/v1/me/profile" -> {
                        getGate?.await()
                        if (getMineStatus != HttpStatusCode.OK) {
                            respond(error(null), getMineStatus, json)
                        } else {
                            respond(mine.json(), HttpStatusCode.OK, json)
                        }
                    }
                    path.startsWith("/v1/profiles/") -> {
                        val answer =
                            answers[
                                path + (
                                    request.url.encodedQuery
                                        .takeIf { it.isNotEmpty() }
                                        ?.let { "?$it" } ?: ""
                                ),
                            ]
                                ?: answers[path]
                        val (status, body) = answer?.invoke(request) ?: (HttpStatusCode.NotFound to NOT_FOUND)
                        profileGate?.await()
                        respond(body, status, json)
                    }
                    else -> respond("{}", HttpStatusCode.NotFound, json)
                }
            }
        store.session = if (signedIn) StoredSession("u", "r", "a", NOW + 900, "Ann") else null
        session =
            SessionManager(
                AuthRemote(client),
                store,
                clock = FixedClock(Instant.fromEpochSeconds(NOW)),
                onEnded = cache::clear,
            )
        auth = AuthRepository(AuthRemote(client), session, DeviceName { null }, cache, analytics = noAnalytics)
        profiles = ProfileRepository(ProfileRemote(client))
    }

    suspend fun restore() = auth.restore()

    /** Signs [userId] in over the account before, as a cookie refresh that answers for another account does. */
    suspend fun switchTo(userId: String) {
        session.signedIn(TokenResponse("token-$userId", 900, null, "session-$userId", userId))
    }

    suspend fun signOut() = auth.signOut()

    fun paths(): List<String> =
        requests.map {
            "${it.method.value} ${it.url.encodedPath}${it.url.encodedQuery.takeIf(
                String::isNotEmpty,
            )?.let { q -> "?$q" }.orEmpty()}"
        }

    fun patches(): List<String> = requests.filter { it.method.value == "PATCH" }.map { (it.body as TextContent).text }

    /** The settings as the backend stores them. */
    data class OwnState(
        val handle: String? = null,
        val displayName: String? = null,
        val bio: String? = null,
        val publicProfile: Boolean = false,
        val showGames: Boolean = false,
        val showWishlist: Boolean = false,
        val hidden: Boolean = false,
    ) {
        fun json(): String =
            """{"handle":${handle.quoted()},"display_name":${displayName.quoted()},"bio":${bio.quoted()},""" +
                """"public_profile":$publicProfile,"show_games":$showGames,""" +
                """"show_wishlist":$showWishlist,"hidden":$hidden}"""

        fun apply(patch: String): OwnState {
            fun bool(key: String) =
                Regex("\"$key\":(true|false)")
                    .find(patch)
                    ?.groupValues
                    ?.get(1)
                    ?.toBooleanStrict()

            fun text(key: String) =
                Regex("\"$key\":(null|\"([^\"]*)\")").find(patch)?.let { it.groupValues[2].ifEmpty { null } }
            return copy(
                handle = Regex("\"handle\":\"([^\"]*)\"").find(patch)?.groupValues?.get(1) ?: handle,
                displayName = if ("\"display_name\"" in patch) text("display_name") else displayName,
                bio = if ("\"bio\"" in patch) text("bio") else bio,
                publicProfile = bool("public_profile") ?: publicProfile,
                showGames = bool("show_games") ?: showGames,
                showWishlist = bool("show_wishlist") ?: showWishlist,
            )
        }

        private fun String?.quoted() = this?.let { "\"$it\"" } ?: "null"
    }

    companion object {
        const val NOW = 1_800_000_000L
        const val ME =
            """{"id":"u","display_name":"Signup Name","profile_name":"Ann","handle":"ann_plays",""" +
                """"created_at":"2026-12-01T00:00:00Z","identities":[],""" +
                """"second_factors":{"authenticator_app":false,"recovery_codes_left":0,"passkeys":0}}"""
        const val NOT_FOUND = """{"error":{"code":"not_found","message":"Not found","request_id":"r"}}"""

        fun error(code: String?) =
            """{"error":{"code":${code?.let { "\"$it\"" } ?: "\"unavailable\""},"message":"m","request_id":"r"}}"""
    }
}
