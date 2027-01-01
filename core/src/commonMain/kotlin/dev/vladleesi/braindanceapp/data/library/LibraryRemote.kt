// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.errorCodeOrNull
import dev.vladleesi.braindanceapp.data.auth.retryAfter
import dev.vladleesi.braindanceapp.data.config.ApiConfig.LibraryEndpoints
import dev.vladleesi.braindanceapp.logger.BLogger
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.retry
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.seconds

/**
 * The backend's library and list routes. Every call throws [LibraryException] on failure, and the caller's own
 * cancellation passes through. Statuses are decided here, not by the HTTP client, because 304, 409, 410, and 412 are
 * answers a caller acts on. The client's retry of gateway failures applies as for every request: each write is safe to
 * send again, because a list ID is chosen by the client, a game on a list is a set, and an entry write carries the
 * version it expects when it must. Safe to send again is not the same as telling what happened, since only the last
 * attempt's answer is seen, so a caller that has to know sends once.
 *
 * Its models are the wire models of the backend's library routes (`docs/openapi.json`, under `/v1/me`). Repositories
 * map them to domain types, and UI state never holds them. Statuses and other open lists stay strings, so a value from
 * a newer API decodes.
 */
@Suppress("TooManyFunctions")
class LibraryRemote(
    private val httpClient: HttpClient,
) {
    /** Counts, lists with covers, and the account's limits. Pass the last [Revalidated.Fresh.etag] to save the body. */
    suspend fun overview(ifNoneMatch: String? = null): Revalidated<LibraryOverview> =
        revalidated {
            httpClient.get(LibraryEndpoints.OVERVIEW) { ifNoneMatch?.let { header(HttpHeaders.IfNoneMatch, it) } }
        }

    /**
     * One page of a shelf. [status] narrows the collection only. [cursor] comes from the previous page and works only
     * with the same other arguments. [query] is a search that [LibraryRules.cleanSearch] accepts.
     */
    @Suppress("LongParameterList")
    suspend fun shelf(
        shelf: Shelf,
        status: LibraryStatus? = null,
        order: ShelfOrder? = null,
        query: String? = null,
        cursor: String? = null,
        limit: Int? = null,
        ifNoneMatch: String? = null,
    ): Revalidated<ShelfPage> =
        revalidated {
            httpClient.get(LibraryEndpoints.LIBRARY) {
                parameter("shelf", shelf.apiName)
                status?.let { parameter("status", it.apiName) }
                order?.let { parameter(SORT, it.apiName) }
                query?.let { parameter(QUERY, it) }
                cursor?.let { parameter(CURSOR, it) }
                limit?.let { parameter(LIMIT, it) }
                ifNoneMatch?.let { header(HttpHeaders.IfNoneMatch, it) }
            }
        }

    suspend fun entry(gameId: Long): LibraryEntry = send { httpClient.get(LibraryEndpoints.entry(gameId)) }.read()

    /** Whether the game is in the library and on which lists. Never fails for a game the player does not have. */
    suspend fun gameState(gameId: Long): GameState = send { httpClient.get(LibraryEndpoints.game(gameId)) }.read()

    /**
     * Sets the fields in [change], creating the entry when it is new (which needs a status). [ifMatch] is the version
     * the entry must have (412 otherwise). [createOnly] fails with 412 when the entry exists. [once] sends one attempt,
     * so that an answer that refuses the change cannot follow an attempt that made it.
     */
    suspend fun save(
        gameId: Long,
        change: LibraryEntryChange,
        ifMatch: Long? = null,
        createOnly: Boolean = false,
        once: Boolean = false,
    ): SavedEntry {
        val response =
            send {
                httpClient.patch(LibraryEndpoints.entry(gameId)) {
                    if (once) retry { noRetry() }
                    jsonBody(change)
                    requireVersion(ifMatch)
                    if (createOnly) header(HttpHeaders.IfNoneMatch, "*")
                }
            }
        return SavedEntry(response.read(), created = response.status == HttpStatusCode.Created)
    }

    /** Removes the entry. [ifMatch] is the version it must have. A game that is not in the library is a NotFound. */
    suspend fun remove(
        gameId: Long,
        ifMatch: Long? = null,
    ) {
        send {
            httpClient.delete(LibraryEndpoints.entry(gameId)) { requireVersion(ifMatch) }
        }
    }

    /**
     * Changes after [cursor], up to [limit] (500 at most). Start without a cursor. A cursor is opaque: it is the one
     * the previous answer gave, sent back unchanged. The server refuses any other with 400 `invalid_cursor`
     * ([LibraryProblem.Invalid]), and answers 410 for one whose copy may have missed a removal
     * ([LibraryProblem.CursorExpired]). Both mean start again without a cursor.
     */
    suspend fun changes(
        cursor: String? = null,
        limit: Int? = null,
    ): LibraryChanges =
        send {
            httpClient.get(LibraryEndpoints.CHANGES) {
                cursor?.let { parameter(CURSOR, it) }
                limit?.let { parameter(LIMIT, it) }
            }
        }.read()

    /** Sends up to 100 offline changes, each answered on its own. */
    suspend fun sync(changes: List<SyncChange>): SyncResponse =
        send { httpClient.post(LibraryEndpoints.SYNC) { jsonBody(SyncRequest(changes)) } }.read()

    /** The server's time, whether imports are open, their limits and sources. A server without imports: NotFound. */
    suspend fun imports(): ImportsInfo = send { httpClient.get(LibraryEndpoints.IMPORTS) }.read()

    /**
     * Saves one batch of an import. Sent once, because only the caller knows whether an unanswered batch counts as
     * saved, and with patience, because the server may take 25 seconds.
     */
    suspend fun saveImport(request: ImportRequest): ImportAnswer =
        send {
            httpClient.post(LibraryEndpoints.IMPORT_GAMES) {
                retry { noRetry() }
                timeout { requestTimeoutMillis = IMPORT_TIMEOUT.inWholeMilliseconds }
                jsonBody(request)
            }
        }.read()

    /**
     * Finds the games of [rows]. Sent once, because the request is counted against the account, and with patience,
     * because the server may take 25 seconds.
     */
    suspend fun matchImport(rows: List<ImportMatchRow>): ImportMatchAnswer =
        send {
            httpClient.post(LibraryEndpoints.IMPORT_MATCH) {
                retry { noRetry() }
                timeout { requestTimeoutMillis = IMPORT_TIMEOUT.inWholeMilliseconds }
                jsonBody(ImportMatchRequest(rows))
            }
        }.read()

    /** Takes back part of an import. Sent again until the answer says it is done. */
    suspend fun undoImport(importId: String): ImportUndo =
        send {
            httpClient.post(LibraryEndpoints.IMPORT_UNDO) {
                retry { noRetry() }
                timeout { requestTimeoutMillis = IMPORT_TIMEOUT.inWholeMilliseconds }
                jsonBody(ImportUndoRequest(importId))
            }
        }.read()

    /** Which of [ids], 100 at most, are in the library. It only reads. */
    suspend fun standings(ids: List<Long>): StandingsAnswer =
        send { httpClient.post(LibraryEndpoints.STANDINGS) { jsonBody(StandingsRequest(ids)) } }.read()

    /**
     * Makes a list with the ID the client chose, public when [isPublic] is true. Sending it again answers with the
     * stored list. The ID of a deleted list is refused with `list_deleted`, and an ID is never reused.
     */
    suspend fun createList(
        id: String,
        name: String,
        description: String? = null,
        isPublic: Boolean = false,
    ): CreatedList {
        val response =
            send {
                httpClient.post(
                    LibraryEndpoints.LISTS,
                ) { jsonBody(NewList(id, name, description, isPublic.takeIf { it })) }
            }
        return CreatedList(response.read(), created = response.status == HttpStatusCode.Created)
    }

    /** Renames a list or changes its description (a [JsonNull] clears it). [ifMatch] is the version it must have. */
    suspend fun updateList(
        id: String,
        change: ListChange,
        ifMatch: Long? = null,
    ): LibraryList =
        send {
            httpClient.patch(LibraryEndpoints.list(id)) {
                jsonBody(change)
                requireVersion(ifMatch)
            }
        }.read()

    /**
     * Deletes a list and its games for good. Nothing can bring them back, so ask the player first. Deleting one that
     * is already deleted succeeds, and `list_not_found` also means it is gone.
     */
    suspend fun deleteList(id: String) {
        send { httpClient.delete(LibraryEndpoints.list(id)) }
    }

    /** One page of a list's games. The first page carries the list. */
    @Suppress("LongParameterList")
    suspend fun listGames(
        id: String,
        order: ListOrder? = null,
        query: String? = null,
        cursor: String? = null,
        limit: Int? = null,
    ): ListGamesPage =
        send {
            httpClient.get(LibraryEndpoints.listGames(id)) {
                order?.let { parameter(SORT, it.apiName) }
                query?.let { parameter(QUERY, it) }
                cursor?.let { parameter(CURSOR, it) }
                limit?.let { parameter(LIMIT, it) }
            }
        }.read()

    /** Puts a game on a list. Adding one that is already there succeeds. */
    suspend fun addToList(
        listId: String,
        gameId: Long,
    ): AddedListGame {
        val response = send { httpClient.post(LibraryEndpoints.listGames(listId)) { jsonBody(AddListGame(gameId)) } }
        return AddedListGame(response.read(), created = response.status == HttpStatusCode.Created)
    }

    /** Takes a game off a list. Removing one that is not there succeeds. */
    suspend fun removeFromList(
        listId: String,
        gameId: Long,
    ) {
        send { httpClient.delete(LibraryEndpoints.listGame(listId, gameId)) }
    }

    private suspend inline fun <reified T : Any> revalidated(
        noinline request: suspend () -> HttpResponse,
    ): Revalidated<T> {
        val response = send(request)
        val etag = response.headers[HttpHeaders.ETag]
        return if (response.status == HttpStatusCode.NotModified) {
            Revalidated.NotModified(etag)
        } else {
            Revalidated.Fresh(response.read<T>(), etag)
        }
    }

    /**
     * Sends a request and returns the answer when it is a success or 304. Every other answer is a [LibraryException].
     * The client expects success, so Ktor reports 3xx, 4xx, and 5xx as a [ResponseException] carrying the answer, which
     * is read here like any other.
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
                // An ID that is not a valid path segment: the caller's bug, not a lost connection.
                throw error
            } catch (
                // The browser engine reports a failed fetch as a JsError, a Throwable that is not an Exception.
                @Suppress("TooGenericExceptionCaught") error: Throwable,
            ) {
                throw LibraryException(LibraryProblem.Network, error)
            }
        val status = response.status
        if (status.value in SUCCESS || status == HttpStatusCode.NotModified) return response
        throw failure(response, refused)
    }

    private suspend fun failure(
        response: HttpResponse,
        cause: Throwable?,
    ): LibraryException {
        val code = response.errorCodeOrNull()
        val problem =
            LibraryProblem.forAnswer(
                response.status.value,
                code,
                retryAfter(response.headers[HttpHeaders.RetryAfter]),
                response.headers[HttpHeaders.ETag],
            )
        return LibraryException(problem, cause)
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
            throw LibraryException(LibraryProblem.Unknown(status.value, null), error)
        }

    /** `If-Match: "<version>"` when the write must find that version. */
    private fun HttpRequestBuilder.requireVersion(version: Long?) {
        version?.let { header(HttpHeaders.IfMatch, "\"$it\"") }
    }

    private inline fun <reified T : Any> HttpRequestBuilder.jsonBody(body: T) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private companion object {
        val SUCCESS = 200..299
        const val SORT = "sort"
        const val QUERY = "q"
        const val CURSOR = "cursor"
        const val LIMIT = "limit"
        val IMPORT_TIMEOUT = 30.seconds
    }
}

/** A JSON null, to send in a change where the field must be cleared. */
val clearField: JsonNull = JsonNull

/** A JSON string for a change's text field. */
fun field(text: String): JsonPrimitive = JsonPrimitive(text)
