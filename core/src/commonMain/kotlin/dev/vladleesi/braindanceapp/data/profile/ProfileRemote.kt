// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.auth.errorCodeOrNull
import dev.vladleesi.braindanceapp.data.auth.retryAfter
import dev.vladleesi.braindanceapp.data.config.ApiConfig.ProfileEndpoints
import dev.vladleesi.braindanceapp.logger.BLogger
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException

/**
 * The backend's profile routes. Every call throws [ProfileException] on failure, and the caller's own cancellation
 * passes through. The public reads take no identity: [ProfileEndpoints] keeps the token and credentials off them, so an
 * answer is the same whoever asks. Statuses are decided here, not by the HTTP client.
 *
 * Its models are the wire models of `docs/openapi.json` (`/v1/me/profile` and `/v1/profiles`). Repositories map them
 * to domain types, and UI state never holds them.
 */
class ProfileRemote(
    private val httpClient: HttpClient,
) {
    /** The player's own settings. Needs a signed-in session. */
    suspend fun mine(): MyProfile = send { httpClient.get(ProfileEndpoints.MINE) }.read()

    /** Applies [change] to the player's own profile and returns the result. */
    suspend fun update(change: ProfileChange): MyProfile =
        send {
            httpClient.patch(ProfileEndpoints.MINE) {
                contentType(ContentType.Application.Json)
                setBody(change)
            }
        }.read()

    suspend fun profile(handle: String): PublicProfile =
        send { httpClient.get(ProfileEndpoints.profile(handle)) }.read()

    /** One page of the games. Every page of one read must pass the same [status], [sort], and [limit]. */
    @Suppress("LongParameterList")
    suspend fun games(
        handle: String,
        status: String?,
        sort: String,
        cursor: String?,
        limit: Int,
    ): PublicGamesPage =
        send {
            httpClient.get(ProfileEndpoints.games(handle)) {
                status?.let { parameter(STATUS, it) }
                parameter(SORT, sort)
                cursor?.let { parameter(CURSOR, it) }
                parameter(LIMIT, limit)
            }
        }.read()

    suspend fun wishlist(
        handle: String,
        sort: String,
        cursor: String?,
        limit: Int,
    ): PublicGamesPage =
        send {
            httpClient.get(ProfileEndpoints.wishlist(handle)) {
                parameter(SORT, sort)
                cursor?.let { parameter(CURSOR, it) }
                parameter(LIMIT, limit)
            }
        }.read()

    suspend fun lists(
        handle: String,
        cursor: String?,
        limit: Int,
    ): PublicListsPage =
        send {
            httpClient.get(ProfileEndpoints.lists(handle)) {
                cursor?.let { parameter(CURSOR, it) }
                parameter(LIMIT, limit)
            }
        }.read()

    /** One page of a list's games. The first page carries the list. */
    @Suppress("LongParameterList")
    suspend fun list(
        handle: String,
        listId: String,
        sort: String,
        cursor: String?,
        limit: Int,
    ): PublicListPage =
        send {
            httpClient.get(ProfileEndpoints.list(handle, listId)) {
                parameter(SORT, sort)
                cursor?.let { parameter(CURSOR, it) }
                parameter(LIMIT, limit)
            }
        }.read()

    /**
     * Sends a request and returns the answer when it is a success. The client expects success, so Ktor reports 4xx and
     * 5xx as a [ResponseException] carrying the answer, which is read here like any other.
     */
    private suspend fun send(request: suspend () -> HttpResponse): HttpResponse {
        var refused: ResponseException? = null
        val response =
            try {
                request()
            } catch (error: ResponseException) {
                refused = error
                error.response
            } catch (error: CancellationException) {
                throw error
            } catch (error: IllegalArgumentException) {
                // A handle or list ID that is not a valid path segment: the caller's bug, not a lost connection.
                throw error
            } catch (
                // The browser engine reports a failed fetch as a JsError, a Throwable that is not an Exception.
                @Suppress("TooGenericExceptionCaught") error: Throwable,
            ) {
                throw ProfileException(ProfileProblem.Network, error)
            }
        if (response.status.value in SUCCESS) return response
        val problem =
            ProfileProblem.forAnswer(
                response.status.value,
                response.errorCodeOrNull(),
                retryAfter(response.headers[HttpHeaders.RetryAfter]),
            )
        throw ProfileException(problem, refused)
    }

    private suspend inline fun <reified T : Any> HttpResponse.read(): T =
        try {
            body<T>()
        } catch (error: CancellationException) {
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            // Only the error's type: its text quotes the answer, which can hold private fields.
            val kind = error::class.simpleName
            BLogger.warning(message = "Unreadable answer with status ${status.value}: $kind")
            throw ProfileException(ProfileProblem.Unknown(status.value, null), error)
        }

    private companion object {
        val SUCCESS = 200..299
        const val STATUS = "status"
        const val SORT = "sort"
        const val CURSOR = "cursor"
        const val LIMIT = "limit"
    }
}
