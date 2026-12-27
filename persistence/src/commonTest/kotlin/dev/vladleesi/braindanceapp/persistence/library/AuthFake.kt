// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf

/**
 * The sign-in routes the sign-out journeys reach, answering as the backend does: a refresh rotates the tokens, logout
 * and logout on every device answer 204, deleting the account answers 202 with the time of the erasure, and a second
 * factor check unlocks what [stepUpRequired] guards. [script] replaces the answer of the n-th request of a route, as in
 * [FakeSyncBackend]. A route is `METHOD /path`, such as `POST /v1/auth/logout`.
 */
internal class AuthFake {
    /** Every request received, as its route, in order. */
    val requests = mutableListOf<String>()

    var script: (route: String, index: Int) -> Scripted? = { _, _ -> null }

    /** Runs before a request is answered, so a test can hold it. */
    var gate: suspend (route: String, index: Int) -> Unit = { _, _ -> }

    /** While true, deleting the account answers that a second factor is needed first. */
    var stepUpRequired = false

    /** While true, a refresh is refused as a session the backend has ended. */
    var refuseRefresh = false

    private var rotations = 1

    fun count(route: String): Int = requests.count { it == route }

    suspend fun handle(
        scope: MockRequestHandleScope,
        request: HttpRequestData,
    ): HttpResponseData {
        val route = "${request.method.value} ${request.url.encodedPath}"
        requests += route
        val index = count(route)
        gate(route, index)
        when (val scripted = script(route, index)) {
            is Scripted.Unreachable -> throw RuntimeException("The server is unreachable")
            is Scripted.Status -> return scope.error(scripted)
            else -> Unit
        }
        return when (route) {
            REFRESH ->
                if (refuseRefresh) {
                    scope.error(Scripted.Status(HttpStatusCode.Unauthorized.value, "unauthorized"))
                } else {
                    rotations += 1
                    scope.respondJson(
                        """{"access_token":"a$rotations","expires_in":900,"refresh_token":"r$rotations",""" +
                            """"session_id":"s1","user_id":"user-a"}""",
                    )
                }
            LOGOUT, LOGOUT_ALL -> scope.respond("", HttpStatusCode.NoContent)
            DELETE_ACCOUNT ->
                if (stepUpRequired) {
                    scope.error(Scripted.Status(HttpStatusCode.Unauthorized.value, "second_factor_required"))
                } else {
                    scope.respondJson("""{"erase_after":"2027-01-12T00:00:00Z"}""", HttpStatusCode.Accepted)
                }
            STEP_UP -> {
                stepUpRequired = false
                scope.respond("", HttpStatusCode.NoContent)
            }
            else -> error("Unexpected request $route")
        }
    }

    private fun MockRequestHandleScope.error(scripted: Scripted.Status): HttpResponseData {
        val code = scripted.code ?: "error"
        val headers =
            buildList {
                add(HttpHeaders.ContentType to listOf("application/json"))
                scripted.retryAfter?.let { add(HttpHeaders.RetryAfter to listOf(it.toString())) }
            }.toTypedArray()
        return respond(
            """{"error":{"code":"$code","message":"x","request_id":"r"}}""",
            HttpStatusCode.fromValue(scripted.status),
            headersOf(*headers),
        )
    }

    companion object {
        const val REFRESH = "POST /v1/auth/refresh"
        const val LOGOUT = "POST /v1/auth/logout"
        const val LOGOUT_ALL = "POST /v1/auth/logout-all"
        const val DELETE_ACCOUNT = "DELETE /v1/me"
        const val STEP_UP = "POST /v1/me/mfa/verify"
        const val SYNC = "POST /v1/me/library/sync"

        /** Whether [route] is one of this fake's. The library's routes belong to [FakeSyncBackend]. */
        fun owns(path: String): Boolean = !path.startsWith("/v1/me/library")
    }
}
