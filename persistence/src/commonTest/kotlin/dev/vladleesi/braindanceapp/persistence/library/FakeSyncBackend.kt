// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryChanges
import dev.vladleesi.braindanceapp.data.library.LibraryEntry
import dev.vladleesi.braindanceapp.data.library.LibraryGame
import dev.vladleesi.braindanceapp.data.library.LibraryLimits
import dev.vladleesi.braindanceapp.data.library.LibraryList
import dev.vladleesi.braindanceapp.data.library.LibraryOverview
import dev.vladleesi.braindanceapp.data.library.ListItem
import dev.vladleesi.braindanceapp.data.library.OverviewList
import dev.vladleesi.braindanceapp.data.library.StatusCounts
import dev.vladleesi.braindanceapp.data.library.SyncChange
import dev.vladleesi.braindanceapp.data.library.SyncChangeResult
import dev.vladleesi.braindanceapp.data.library.SyncResponse
import dev.vladleesi.braindanceapp.data.models.games.Cover
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Instant

/** What the fake server answers to one request instead of its own logic. */
internal sealed interface Scripted {
    /**
     * An error status in the backend's envelope. Every answer of the backend carries a code: [code], or the one the
     * backend gives its status when it names none (for example `payload_too_large` for 413).
     */
    class Status(
        val status: Int,
        val code: String? = null,
        val retryAfter: Int? = null,
    ) : Scripted

    /** What a proxy or gateway in front of the backend answers: a status and no error body at all. */
    class Gateway(
        val status: Int,
        val retryAfter: Int? = null,
    ) : Scripted

    /** The server applies the request, but the answer is lost on the way. */
    data object LostAfterApply : Scripted

    /** The server applies the request, then a proxy answers [status] without the server's body, as on a timeout. */
    class GatewayAfterApply(
        val status: Int,
    ) : Scripted

    /** The server applies the request, and what arrives is a 200 that is not the server's answer. */
    data object GarbageAfterApply : Scripted

    /** The request never arrives. */
    data object Unreachable : Scripted

    /** The feed's answer is the normal one, with this text as its cursor: a server that broke its contract. */
    class WithCursor(
        val cursor: String,
    ) : Scripted
}

/**
 * How a change's answer breaks the contract, for the changes of the real API that always carry state or a result.
 * [apply] says whether the server applied the change before answering.
 */
internal class Breakage(
    val kind: Kind,
    val apply: Boolean,
) {
    enum class Kind {
        /** `applied` without the entry, list or item. */
        AppliedWithoutState,

        /** `ignored` without the entry, list or item. */
        IgnoredWithoutState,

        /** The change was applied and the answer says `ignored`, with the state. */
        IgnoredWithState,

        /** An outcome this app does not know, with the state. */
        UnknownOutcome,

        /** No result for the change at all. */
        MissingResult,
    }
}

/**
 * The library routes of the backend, enough for the sync engine and checked against recorded answers of the real
 * server (see `FakeSyncBackendRecordingTest`): the change feed with an opaque cursor and a floor under which a copy
 * expires, the batch route with per-field last-writer-wins and delete-wins, and the overview. Other devices' changes
 * are made with the `server*` functions, through the same code as a device's change. Tests script failures through
 * [script] and hold requests with [gate] and [gateAfterApply].
 *
 * Where the real server differs from what looks natural, the fake follows the server. A game that IGDB must be asked
 * about is checked before the list it goes on, so an unknown game on a deleted list is `game_not_found`.
 */
@Suppress("TooManyFunctions", "LargeClass")
internal class FakeSyncBackend(
    private val now: () -> Long,
) {
    private class Entry(
        val gameId: Long,
        var fields: MutableMap<String, JsonElement> = mutableMapOf(),
        val times: MutableMap<String, Long> = mutableMapOf(),
        var removed: Boolean = false,
        var version: Long = 0,
        var addedAt: Long = 0,
        var seq: Long = 0,
        var updatedAt: Long = 0,
    )

    @Suppress("LongParameterList")
    private class ServerList(
        val id: String,
        var name: String?,
        var description: String?,
        var deleted: Boolean,
        var version: Long,
        val createdAt: Long,
        var updatedAt: Long,
        var seq: Long,
        val times: MutableMap<String, Long> = mutableMapOf(),
    )

    @Suppress("LongParameterList")
    private class Item(
        val listId: String,
        val gameId: Long,
        var removed: Boolean,
        var addedAt: Long,
        var presenceAt: Long,
        var seq: Long,
    )

    private class Rejection(
        val code: String,
    ) : Exception(code)

    private class Merge(
        val fields: Map<String, JsonElement>,
        val removed: Boolean,
        val times: Map<String, Long>,
    )

    private val entries = mutableMapOf<Long, Entry>()
    private val lists = mutableMapOf<String, ServerList>()
    private val items = mutableMapOf<Pair<String, Long>, Item>()
    private val games = mutableMapOf<Long, LibraryGame>()
    private val known = mutableSetOf<Long>()
    private var seq = 0L
    private var silent = 0L
    private var tombstonesAdded = 0

    /**
     * What pruning forgot, as the server keeps it per account: the newest time in any pruned entry's field times, the
     * newest presence time of any pruned list game, and whether a list was pruned. A change that says `known` and finds
     * no row is judged against them.
     */
    var prunedEntryAt: Long? = null
        private set
    var prunedItemAt: Long? = null
        private set
    var listsPruned = false
        private set

    /** Cursors answer 410 `cursor_expired` when the floor is above their position and their walk start. */
    var floor = 0L
    var limits = LibraryLimits(games = 5000, lists = 50, gamesPerList = 1000, listGamesTotal = 5000)

    /** Removals, removed games on lists and deleted lists the server keeps. The oldest are pruned and raise [floor]. */
    var tombstoneCap = DEFAULT_TOMBSTONES

    /** Games the server does not know: adding one is rejected with `game_not_found`. */
    val unknownGames = mutableSetOf<Long>()

    /** While true, IGDB cannot be asked: a new game is deferred, and a game the server already knows still works. */
    var igdbDown = false

    /** Games whose facts IGDB cannot give now, even though the server has seen them before. */
    val unavailableGames = mutableSetOf<Long>()

    /** The requests received, as `GET changes`, `POST sync` and `GET overview`. */
    val requests = mutableListOf<String>()

    /** The virtual time of each request in [requests], in epoch milliseconds. */
    val requestTimes = mutableListOf<Long>()

    /** The cursor each `GET changes` carried, in order: null for a request that starts a walk from the beginning. */
    val cursorsAsked = mutableListOf<String?>()

    /** The `fields` of each change received on `POST sync`, in order. */
    val received = mutableListOf<SyncChange>()

    /** The size of every `POST sync` body in bytes. */
    val bodySizes = mutableListOf<Int>()

    /** The text of every `POST sync` body, as the device sent it. */
    val bodies = mutableListOf<String>()

    /** Decides the answer to the n-th request (from 1) of a route, or null to answer normally. */
    var script: (route: String, index: Int) -> Scripted? = { _, _ -> null }

    /** Runs before a request is applied and answered, so a test can hold it. */
    var gate: suspend (route: String, index: Int) -> Unit = { _, _ -> }

    /** Runs after a request was applied and before the answer is sent: the server did it, the device does not know. */
    var gateAfterApply: suspend (route: String, index: Int) -> Unit = { _, _ -> }

    /** Overrides the outcome of one change on `POST sync`: an outcome and its error. The change is not applied. */
    var outcome: (SyncChange) -> Pair<String, String?>? = { null }

    /** Makes the answer for a change break the contract in the way it says, or null to answer as the server does. */
    var breakage: (SyncChange) -> Breakage? = { null }

    /** Size above which `POST sync` answers 413, or null. */
    var maxBody: Int? = null

    /** Makes a change that `POST sync` answers 400 `invalid_change`. */
    var invalid: (SyncChange) -> Boolean = { false }

    /** Refuses a whole batch by its content with this answer, before anything in it is applied, or null to take it. */
    var refuseBatch: (List<SyncChange>) -> Scripted? = { null }

    fun count(route: String): Int = requests.count { it == route }

    // The server's side: what another device does, through the code a device's change takes

    fun game(
        id: Long,
        name: String = "Game $id",
        cover: Boolean = true,
        release: dev.vladleesi.braindanceapp.data.library.GameRelease? = null,
        adult: Boolean = false,
    ) {
        known += id
        games[id] =
            LibraryGame(
                igdbGameId = id,
                name = name,
                cover =
                    if (cover &&
                        !adult
                    ) {
                        Cover(id.toInt(), "//images.igdb.com/igdb/image/upload/t_thumb/co$id.jpg")
                    } else {
                        null
                    },
                release = release,
                adult = adult,
            )
    }

    fun serverSetStatus(
        gameId: Long,
        status: String,
        fields: Map<String, JsonElement> = emptyMap(),
        /** The time the status was set, when it is not now: a later one beats an older change from a device. */
        statusTime: Long? = null,
    ) {
        ensureGame(gameId)
        val at = statusTime ?: now()
        val entry = entries[gameId]
        val change = fields + ("status" to JsonPrimitive(status))
        val merge = mergeEntry(entry, change, remove = false, at = at, force = true)
        if (merge != null) writeEntry(gameId, entry, merge, at)
        pruneAfter()
    }

    /** Adds an entry that the change feed will not deliver after change 1, as a count that drifted. */
    fun serverSilentSetStatus(
        gameId: Long,
        status: String,
    ) {
        ensureGame(gameId)
        silent += 1
        entries[gameId] =
            Entry(
                gameId = gameId,
                fields = mutableMapOf("status" to JsonPrimitive(status)),
                times = mutableMapOf("status" to now(), PRESENCE to now()),
                version = 1,
                addedAt = now(),
                seq = 1,
                updatedAt = now(),
            )
    }

    /** The server no longer knows the game's facts, as when IGDB dropped it. */
    fun serverForgetGame(id: Long) {
        games.remove(id)
    }

    fun serverRemove(gameId: Long) {
        val entry = entries[gameId] ?: return
        val merge = mergeEntry(entry, emptyMap(), remove = true, at = now(), force = true)
        if (merge != null) writeEntry(gameId, entry, merge, now())
        pruneAfter()
    }

    fun serverCreateList(
        id: String,
        name: String,
    ) {
        createList(id, name, null, now())
    }

    fun serverRenameList(
        id: String,
        name: String,
    ) {
        editList(id, mapOf(NAME to name), now(), force = true)
    }

    /** Makes a live list break the contract by having no name. */
    fun serverBreakList(id: String) {
        val list = lists.getValue(id)
        list.name = null
        list.seq = ++seq
    }

    fun serverMendList(
        id: String,
        name: String,
    ) {
        val list = lists.getValue(id)
        list.name = name
        list.seq = ++seq
    }

    fun serverDeleteList(id: String) {
        deleteList(id)
        pruneAfter()
    }

    fun serverAddToList(
        listId: String,
        gameId: Long,
    ) {
        ensureGame(gameId)
        check(addItem(listId, gameId, now(), force = true, enforceCaps = false) is ItemAdd.Added) { "No list $listId" }
    }

    fun serverRemoveFromList(
        listId: String,
        gameId: Long,
    ) {
        removeItem(listId, gameId, now(), force = true)
        pruneAfter()
    }

    /** The newest change number: the server's cursor. */
    fun head(): Long = seq

    fun liveEntries(): Map<Long, String> =
        entries
            .filterValues { !it.removed }
            .mapValues {
                it.value.fields["status"]
                    ?.jsonPrimitive
                    ?.contentOrNull
                    .orEmpty()
            }

    fun entryFields(gameId: Long): Map<String, JsonElement> = entries[gameId]?.fields.orEmpty() - "status"

    /** The version of the entry, or null when the server never had it. */
    fun entryVersion(gameId: Long): Long? = entries[gameId]?.version

    /** Whether the server holds a removal for the game. */
    fun hasTombstone(gameId: Long): Boolean = entries[gameId]?.removed == true

    fun listName(id: String): String? = lists[id]?.takeIf { !it.deleted }?.name

    fun listExists(id: String): Boolean = lists[id]?.deleted == false

    fun listCount(): Int = lists.values.count { !it.deleted }

    fun listItems(id: String): Set<Long> =
        items.values
            .filter { it.listId == id && !it.removed }
            .map { it.gameId }
            .toSet()

    /** The change number inside a cursor this fake gave, or null for text that is not one. */
    fun positionOf(cursor: String?): Long? = cursor?.let { decode(it) }?.position

    /** How many tombstones the server holds now. */
    fun tombstones(): Int = tombstoneCount()

    // IGDB

    private fun ensureGame(id: Long) {
        known += id
        if (id !in games) game(id)
    }

    private enum class GameState { Known, Unknown, Unavailable }

    private fun gameState(id: Long): GameState =
        when {
            id in unavailableGames -> GameState.Unavailable
            id in known -> GameState.Known
            igdbDown -> GameState.Unavailable
            id in unknownGames -> GameState.Unknown
            else -> GameState.Known
        }

    // The feed's cursor: `p.s.b` in base64url, where b binds the numbers so that an edited cursor is refused

    private class Cursor(
        val position: Long,
        val walkStart: Long,
    )

    @OptIn(ExperimentalEncodingApi::class)
    private fun encode(cursor: Cursor): String =
        Base64.UrlSafe
            .withPadding(Base64.PaddingOption.ABSENT)
            .encode(
                "${cursor.position}.${cursor.walkStart}.${binding(
                    cursor.position,
                    cursor.walkStart,
                )}".encodeToByteArray(),
            )

    @OptIn(ExperimentalEncodingApi::class)
    private fun decode(text: String): Cursor? {
        if (text.length > MAX_CURSOR_LENGTH) return null
        val decoded =
            try {
                Base64.UrlSafe
                    .withPadding(Base64.PaddingOption.ABSENT)
                    .decode(text)
                    .decodeToString()
            } catch (error: IllegalArgumentException) {
                return null
            }
        val parts = decoded.split('.')
        if (parts.size != CURSOR_PARTS || parts.take(2).any { !CANONICAL_NUMBER.matches(it) }) return null
        val position = parts[0].toLongOrNull() ?: return null
        val walkStart = parts[1].toLongOrNull() ?: return null
        return Cursor(position, walkStart).takeIf { parts[2] == binding(position, walkStart) }
    }

    private fun binding(
        position: Long,
        walkStart: Long,
    ): String {
        var hash = FNV_OFFSET
        "feed.$position.$walkStart".forEach { hash = (hash xor it.code.toLong()) * FNV_PRIME }
        return (hash and BINDING_MASK).toString(HEX).padStart(BINDING_DIGITS, '0')
    }

    // HTTP

    suspend fun handle(
        scope: MockRequestHandleScope,
        request: HttpRequestData,
    ): HttpResponseData {
        val route =
            when {
                request.url.encodedPath.endsWith("/changes") -> "GET changes"
                request.url.encodedPath.endsWith("/sync") -> "POST sync"
                request.url.encodedPath.endsWith("/overview") -> "GET overview"
                else -> error("Unexpected request ${request.url}")
            }
        requests += route
        requestTimes += now()
        val index = count(route)
        gate(route, index)
        val scripted = script(route, index)
        if (scripted is Scripted.Unreachable) throw RuntimeException("The server is unreachable")
        if (scripted is Scripted.Status) return fail(scope, scripted)
        if (scripted is Scripted.Gateway) return gateway(scope, scripted.status, scripted.retryAfter)
        val response =
            when (route) {
                "GET changes" -> changes(scope, request, (scripted as? Scripted.WithCursor)?.cursor)
                "POST sync" -> sync(scope, request)
                else -> overview(scope, request)
            }
        gateAfterApply(route, index)
        return when (scripted) {
            Scripted.LostAfterApply -> throw RuntimeException("The answer was lost")
            is Scripted.GatewayAfterApply -> gateway(scope, scripted.status, null)
            Scripted.GarbageAfterApply -> scope.respond("<html>not the server", HttpStatusCode.OK, jsonHeaders())
            else -> response
        }
    }

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, "application/json")

    private fun fail(
        scope: MockRequestHandleScope,
        scripted: Scripted.Status,
    ): HttpResponseData =
        failWith(scope, scripted.status, scripted.code ?: defaultCode(scripted.status), scripted.retryAfter)

    private fun failWith(
        scope: MockRequestHandleScope,
        status: Int,
        code: String,
        retryAfter: Int? = null,
    ): HttpResponseData {
        val headers =
            buildList {
                add(HttpHeaders.ContentType to listOf("application/json"))
                retryAfter?.let { add(HttpHeaders.RetryAfter to listOf(it.toString())) }
            }.toTypedArray()
        val body = """{"error":{"code":"$code","message":"x"}}"""
        return scope.respond(body, HttpStatusCode.fromValue(status), headersOf(*headers))
    }

    private fun gateway(
        scope: MockRequestHandleScope,
        status: Int,
        retryAfter: Int?,
    ): HttpResponseData {
        val headers = retryAfter?.let { headersOf(HttpHeaders.RetryAfter, it.toString()) } ?: headersOf()
        return scope.respond("", HttpStatusCode.fromValue(status), headers)
    }

    /** The code the backend gives an error that names none, by status. */
    private fun defaultCode(status: Int): String =
        when (status) {
            HTTP_BAD_REQUEST -> "bad_request"
            HTTP_UNAUTHORIZED -> "unauthorized"
            HTTP_FORBIDDEN -> "forbidden"
            HTTP_NOT_FOUND -> "not_found"
            HTTP_CONFLICT -> "conflict"
            HTTP_TOO_LARGE -> "payload_too_large"
            HTTP_UNSUPPORTED -> "unsupported_media_type"
            HTTP_RATE_LIMITED -> "rate_limited"
            HTTP_INTERNAL -> "internal"
            HTTP_BAD_GATEWAY -> "upstream_unavailable"
            HTTP_UNAVAILABLE -> "unavailable"
            else -> "error"
        }

    private fun etag(): String = "\"s$seq-$silent\""

    private fun overview(
        scope: MockRequestHandleScope,
        request: HttpRequestData,
    ): HttpResponseData {
        val etag = etag()
        if (request.headers[HttpHeaders.IfNoneMatch] == etag) {
            return scope.respond("", HttpStatusCode.NotModified, headersOf(HttpHeaders.ETag, etag))
        }
        val live = entries.values.filter { !it.removed }

        fun count(status: String) = live.count { it.fields["status"]?.jsonPrimitive?.contentOrNull == status }
        val body =
            LibraryOverview(
                collection =
                    StatusCounts(
                        total = live.count { it.fields["status"]?.jsonPrimitive?.contentOrNull != WISHLIST },
                        playing = count("playing"),
                        completed = count("completed"),
                        backlog = count("backlog"),
                        paused = count("paused"),
                        dropped = count("dropped"),
                    ),
                wishlist = count(WISHLIST),
                lists =
                    lists.values
                        .filter { !it.deleted }
                        .sortedWith(compareBy<ServerList>({ it.createdAt }, { it.id }))
                        .map { list ->
                            OverviewList(
                                id = list.id,
                                name = list.name.orEmpty(),
                                description = list.description,
                                gameCount = liveItemCount(list.id),
                                deleted = false,
                                version = list.version,
                                createdAt = time(list.createdAt),
                                updatedAt = time(list.updatedAt),
                                covers = emptyList(),
                            )
                        },
                limits = limits,
            )
        return scope.respond(
            Json.encodeToString(LibraryOverview.serializer(), body),
            HttpStatusCode.OK,
            headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.ETag to listOf(etag)),
        )
    }

    private fun liveItemCount(listId: String) = items.values.count { it.listId == listId && !it.removed }

    private fun changes(
        scope: MockRequestHandleScope,
        request: HttpRequestData,
        cursorOverride: String?,
    ): HttpResponseData {
        val limitText = request.url.parameters["limit"]
        val limit =
            if (limitText == null) {
                DEFAULT_LIMIT
            } else {
                limitText.toIntOrNull()?.takeIf { it in 1..MAX_LIMIT }
                    ?: return failWith(scope, HTTP_BAD_REQUEST, "bad_request")
            }
        val cursorText = request.url.parameters["cursor"]
        cursorsAsked += cursorText
        val cursor = cursorText?.let { decode(it) ?: return failWith(scope, HTTP_BAD_REQUEST, INVALID_CURSOR) }
        if (cursor != null && maxOf(cursor.position, cursor.walkStart) > seq) {
            return failWith(scope, HTTP_BAD_REQUEST, INVALID_CURSOR)
        }
        val position = cursor?.position ?: 0L
        val walkStart = if (cursor == null || position == 0L) seq else cursor.walkStart
        if (position > 0 && floor > maxOf(position, walkStart)) return failWith(scope, HTTP_GONE, "cursor_expired")
        val all =
            buildList<Pair<Long, Any>> {
                // Only what the counter had reached when the page began: a row numbered above it is not read.
                entries.values.filter { it.seq in (position + 1)..seq }.forEach { add(it.seq to it) }
                lists.values.filter { it.seq in (position + 1)..seq }.forEach { add(it.seq to it) }
                items.values.filter { it.seq in (position + 1)..seq }.forEach { add(it.seq to it) }
            }.sortedBy { it.first }
        val page = all.take(limit)
        val gameIds = HashSet<Long>()
        val entryRows = mutableListOf<LibraryEntry>()
        val listRows = mutableListOf<LibraryList>()
        val itemRows = mutableListOf<ListItem>()
        for ((_, row) in page) {
            when (row) {
                is Entry -> {
                    entryRows += entryJson(row.gameId, row)
                    if (!row.removed) gameIds += row.gameId
                }
                is ServerList -> listRows += listJson(row)
                is Item -> {
                    itemRows += itemJson(row)
                    if (!row.removed) gameIds += row.gameId
                }
            }
        }
        val next = Cursor(page.lastOrNull()?.first ?: position, walkStart)
        val body =
            LibraryChanges(
                entries = entryRows,
                lists = listRows,
                listItems = itemRows,
                games = gameIds.sorted().mapNotNull { games[it] },
                cursor = cursorOverride ?: encode(next),
                hasMore = all.size > page.size,
            )
        return scope.respondJson(Json.encodeToString(LibraryChanges.serializer(), body))
    }

    private fun entryJson(
        id: Long,
        entry: Entry,
    ): LibraryEntry =
        LibraryEntry(
            igdbGameId = id,
            status = entry.fields["status"]?.jsonPrimitive?.contentOrNull,
            rating = entry.fields["rating"]?.jsonPrimitive?.contentOrNull,
            hours =
                entry.fields["hours"]
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?.toDouble(),
            platformId =
                entry.fields["platform_id"]
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?.toInt(),
            startedOn = entry.fields["started_on"]?.jsonPrimitive?.contentOrNull,
            finishedOn = entry.fields["finished_on"]?.jsonPrimitive?.contentOrNull,
            notes = entry.fields["notes"]?.jsonPrimitive?.contentOrNull,
            removed = entry.removed,
            version = entry.version,
            addedAt = time(entry.addedAt),
            updatedAt = time(entry.updatedAt),
        )

    private fun listJson(list: ServerList): LibraryList =
        LibraryList(
            id = list.id,
            name = list.name,
            description = list.description,
            gameCount = if (list.deleted) 0 else liveItemCount(list.id),
            deleted = list.deleted,
            version = list.version,
            createdAt = time(list.createdAt),
            updatedAt = time(list.updatedAt),
        )

    private fun itemJson(item: Item) = ListItem(item.listId, item.gameId, time(item.addedAt), item.removed)

    private fun time(millis: Long): String = Instant.fromEpochMilliseconds(millis).toString()

    // POST sync

    private sealed interface Parsed {
        class Changes(
            val changes: List<SyncChange>,
        ) : Parsed

        class Bad(
            val code: String,
        ) : Parsed
    }

    private fun sync(
        scope: MockRequestHandleScope,
        request: HttpRequestData,
    ): HttpResponseData {
        val text = checkNotNull((request.body as? TextContent)?.text)
        bodySizes += text.encodeToByteArray().size
        bodies += text
        if (maxBody?.let { text.encodeToByteArray().size > it } ==
            true
        ) {
            return failWith(scope, HTTP_TOO_LARGE, "payload_too_large")
        }
        val changes =
            when (val parsed = parse(text)) {
                is Parsed.Bad -> return failWith(scope, HTTP_BAD_REQUEST, parsed.code)
                is Parsed.Changes -> parsed.changes
            }
        if (changes.any(invalid)) return failWith(scope, HTTP_BAD_REQUEST, "invalid_change")
        when (val refusal = refuseBatch(changes)) {
            is Scripted.Status -> return fail(scope, refusal)
            is Scripted.Gateway -> return gateway(scope, refusal.status, refusal.retryAfter)
            else -> Unit
        }
        received += changes
        tombstonesAdded = 0
        val results =
            changes.mapNotNull { change ->
                val breakage = breakage(change)
                if (breakage != null) {
                    breakResult(change, breakage)
                } else {
                    apply(change)
                }
            }
        pruneAfter()
        return scope.respondJson(Json.encodeToString(SyncResponse.serializer(), SyncResponse(results)))
    }

    /** The batch the way the backend reads it: whole-request 400s with the code of what is wrong. */
    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    private fun parse(text: String): Parsed {
        val root =
            try {
                Json.parseToJsonElement(text) as? JsonObject
            } catch (error: IllegalArgumentException) {
                null
            } ?: return Parsed.Bad("invalid_request")
        val array = root["changes"] as? JsonArray ?: return Parsed.Bad("invalid_request")
        if (root.keys != setOf("changes") || array.size > MAX_CHANGES) return Parsed.Bad("invalid_request")
        val changes = mutableListOf<SyncChange>()
        for (element in array) {
            val change = element as? JsonObject ?: return Parsed.Bad("invalid_change")
            if (!CHANGE_KEYS.containsAll(change.keys)) return Parsed.Bad("unknown_field")
            val modifiedAt =
                (change["modified_at"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf {
                    try {
                        Instant.parse(it)
                        true
                    } catch (error: IllegalArgumentException) {
                        false
                    }
                } ?: return Parsed.Bad("invalid_modified_at")
            val removed =
                (change["removed"] as? JsonPrimitive)?.booleanOrNull
                    ?: if (change["removed"] == null) false else return Parsed.Bad("invalid_removed")
            val kind =
                (change["kind"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: change["kind"]?.let { "?" }
            val knownValue = change["known"]
            val known =
                when {
                    knownValue == null -> null
                    knownValue is JsonPrimitive && !knownValue.isString && knownValue !is JsonNull ->
                        knownValue.booleanOrNull ?: return Parsed.Bad("invalid_known")
                    else -> return Parsed.Bad("invalid_known")
                }
            val rejected = validate(kind, change, removed)
            if (rejected != null) return Parsed.Bad(rejected)
            changes +=
                SyncChange(
                    kind = kind,
                    igdbGameId = (change["igdb_game_id"] as? JsonPrimitive)?.longOrNull,
                    id = (change["id"] as? JsonPrimitive)?.contentOrNull,
                    listId = (change["list_id"] as? JsonPrimitive)?.contentOrNull,
                    modifiedAt = modifiedAt,
                    fields = change["fields"] as? JsonObject,
                    removed = if (removed) true else null,
                    known = known?.takeIf { it },
                )
        }
        return Parsed.Changes(changes)
    }

    @Suppress("ReturnCount")
    private fun validate(
        kind: String?,
        change: JsonObject,
        removed: Boolean,
    ): String? {
        val fields = change["fields"] as? JsonObject
        return when (kind) {
            null, "entry" -> {
                when {
                    "id" in change || "list_id" in change -> "unknown_field"
                    validGame(change) == null -> "invalid_igdb_game_id"
                    fields != null && !ENTRY_FIELDS.containsAll(fields.keys) -> "unknown_field"
                    removed && !fields.isNullOrEmpty() -> "invalid_change"
                    else -> null
                }
            }
            "list" -> {
                when {
                    "igdb_game_id" in change || "list_id" in change -> "unknown_field"
                    !validListId((change["id"] as? JsonPrimitive)?.contentOrNull) -> "invalid_list_id"
                    fields != null && !LIST_FIELDS.containsAll(fields.keys) -> "unknown_field"
                    fields?.get(NAME)?.let { cleanName(it) == null } == true -> "invalid_name"
                    removed && !fields.isNullOrEmpty() -> "invalid_change"
                    else -> null
                }
            }
            "list_item" -> {
                when {
                    "id" in change || "fields" in change -> "unknown_field"
                    !validListId((change["list_id"] as? JsonPrimitive)?.contentOrNull) -> "invalid_list_id"
                    validGame(change) == null -> "invalid_igdb_game_id"
                    else -> null
                }
            }
            else -> "invalid_kind"
        }
    }

    private fun validGame(change: JsonObject): Long? =
        (change["igdb_game_id"] as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull?.takeIf {
            it in
                1..MAX_GAME_ID
        }

    private fun validListId(text: String?): Boolean = text != null && CANONICAL_UUID.matches(text) && text != NIL_UUID

    private fun cleanName(value: JsonElement): String? =
        (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf {
            it.length in 1..MAX_NAME && it.none { char -> char.isISOControl() }
        }

    @Suppress("CyclomaticComplexMethod", "LongMethod")
    private fun apply(change: SyncChange): SyncChangeResult {
        val kind = change.kind ?: "entry"
        val at = minOf(Instant.parse(change.modifiedAt).toEpochMilliseconds(), now())
        outcome(change)?.let { (outcome, error) ->
            return SyncChangeResult(kind, change.igdbGameId, change.id, change.listId, outcome, error)
        }
        return when (kind) {
            "entry" -> applyEntry(change, at)
            "list" -> applyList(change, at)
            else -> applyItem(change, at)
        }
    }

    /** An answer that breaks the contract. Null for a missing result. */
    private fun breakResult(
        change: SyncChange,
        breakage: Breakage,
    ): SyncChangeResult? {
        val honest = if (breakage.apply) apply(change) else answerWithoutApplying(change)
        return when (breakage.kind) {
            Breakage.Kind.MissingResult -> null
            Breakage.Kind.UnknownOutcome -> honest.copy(outcome = "from_the_future")
            Breakage.Kind.IgnoredWithState -> honest.copy(outcome = "ignored")
            Breakage.Kind.AppliedWithoutState ->
                honest.copy(
                    outcome = "applied",
                    entry = null,
                    list = null,
                    item = null,
                )
            Breakage.Kind.IgnoredWithoutState ->
                honest.copy(
                    outcome = "ignored",
                    entry = null,
                    list = null,
                    item = null,
                )
        }
    }

    private fun answerWithoutApplying(change: SyncChange): SyncChangeResult =
        SyncChangeResult(change.kind ?: "entry", change.igdbGameId, change.id, change.listId, "applied")

    private fun applyEntry(
        change: SyncChange,
        at: Long,
    ): SyncChangeResult {
        val gameId = checkNotNull(change.igdbGameId)
        val current = entries[gameId]

        fun result(
            outcome: String,
            error: String? = null,
            entry: Entry? = current,
        ) = SyncChangeResult("entry", gameId, null, null, outcome, error, entry = entry?.let { entryJson(gameId, it) })
        // No row for a game the device had: its tombstone was pruned, so it is judged against what pruning forgot.
        val judged =
            if (current == null &&
                change.known == true
            ) {
                prunedEntryAt?.let { prunedEntry(gameId, it) }
            } else {
                null
            }
        return try {
            val merge =
                mergeEntry(judged ?: current, change.fields.orEmpty(), change.removed == true, at, force = false)
                    ?: return result("ignored")
            val creating = !merge.removed && ((judged ?: current) == null || (judged ?: current)?.removed == true)
            if (creating) {
                creationRefusal(gameId)?.let { (outcome, error) -> return result(outcome, error) }
            }
            result("applied", entry = writeEntry(gameId, current, merge, at))
        } catch (rejection: Rejection) {
            result("rejected", rejection.code)
        }
    }

    /** The tombstone a pruned entry had as far as the server remembers: removed, every time at [prunedAt]. */
    private fun prunedEntry(
        gameId: Long,
        prunedAt: Long,
    ) = Entry(gameId, removed = true, times = (ENTRY_FIELDS + PRESENCE).associateWith { prunedAt }.toMutableMap())

    /** Why a new entry cannot be made: the cap, a game IGDB lacks, or an IGDB that did not answer. */
    private fun creationRefusal(gameId: Long): Pair<String, String?>? =
        when {
            entries.values.count { !it.removed } >= limits.games -> "rejected" to "library_full"
            else ->
                when (gameState(gameId)) {
                    GameState.Known -> null
                    GameState.Unknown -> "rejected" to "game_not_found"
                    GameState.Unavailable -> "deferred" to null
                }
        }

    /** Last writer wins per field, a removal at the removal time, as on the server. Null when nothing changes. */
    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    private fun mergeEntry(
        current: Entry?,
        changes: Map<String, JsonElement>,
        remove: Boolean,
        at: Long,
        force: Boolean,
    ): Merge? {
        val stored = current?.times.orEmpty()

        fun newer(key: String) = force || stored[key]?.let { at > it } ?: true

        fun timeFor(key: String) = stored[key]?.takeIf { it > at } ?: at
        val wasPresent = current != null && !current.removed
        if (remove) {
            if (!wasPresent || !newer(PRESENCE)) return null
            return Merge(emptyMap(), true, (ENTRY_FIELDS + PRESENCE).associateWith(::timeFor))
        }
        val revive = !wasPresent && newer(PRESENCE)
        if (!wasPresent && !revive) return null
        val fields = if (wasPresent) current.fields.toMutableMap() else mutableMapOf()
        val times = stored.toMutableMap()
        var changed = revive
        for ((field, value) in changes) {
            if (!newer(field)) continue
            times[field] = timeFor(field)
            val before = fields[field]
            if (value is JsonNull) {
                if (before != null) changed = true
                fields.remove(field)
            } else {
                if (before != value) changed = true
                fields[field] = value
            }
        }
        if (revive) times[PRESENCE] = timeFor(PRESENCE)
        if (!changed) return null
        if (fields["status"] == null) throw Rejection("status_required")
        val started = fields["started_on"]?.jsonPrimitive?.contentOrNull
        val finished = fields["finished_on"]?.jsonPrimitive?.contentOrNull
        if (started != null && finished != null && finished < started) throw Rejection("invalid_dates")
        return Merge(fields, false, times)
    }

    private fun writeEntry(
        gameId: Long,
        current: Entry?,
        merge: Merge,
        at: Long,
    ): Entry {
        val moment = now()
        val newStatus = merge.fields["status"]?.jsonPrimitive?.contentOrNull
        val present = current?.takeUnless { it.removed }
        val crossed =
            present != null &&
                !merge.removed &&
                (present.fields["status"]?.jsonPrimitive?.contentOrNull == WISHLIST) != (newStatus == WISHLIST)
        val addedAt = if (present == null || crossed) at else present.addedAt
        val entry = current ?: Entry(gameId).also { entries[gameId] = it }
        entry.fields = merge.fields.toMutableMap()
        entry.times.clear()
        entry.times.putAll(merge.times)
        entry.removed = merge.removed
        entry.version += 1
        entry.addedAt = addedAt
        entry.seq = ++seq
        entry.updatedAt = moment
        if (merge.removed) tombstonesAdded += 1 else ensureGame(gameId)
        return entry
    }

    // Lists

    private sealed interface ListCreate {
        class Created(
            val list: ServerList,
        ) : ListCreate

        class Existing(
            val list: ServerList,
        ) : ListCreate

        data object Deleted : ListCreate

        data object LimitReached : ListCreate
    }

    private sealed interface ListEdit {
        class Saved(
            val list: ServerList,
        ) : ListEdit

        class Unchanged(
            val list: ServerList,
        ) : ListEdit

        data object NotFound : ListEdit

        data object Deleted : ListEdit
    }

    private sealed interface ListDelete {
        class Done(
            val list: ServerList,
        ) : ListDelete

        class Unchanged(
            val list: ServerList,
        ) : ListDelete

        data object NotFound : ListDelete
    }

    private fun createList(
        id: String,
        name: String,
        description: String?,
        at: Long,
        enforceCaps: Boolean = false,
    ): ListCreate {
        lists[id]?.let { return if (it.deleted) ListCreate.Deleted else ListCreate.Existing(it) }
        if (enforceCaps && lists.values.count { !it.deleted } >= limits.lists) return ListCreate.LimitReached
        val moment = now()
        val list = ServerList(id, name, description, false, 1, moment, moment, ++seq, mutableMapOf(NAME to at))
        if (description != null) list.times[DESCRIPTION] = at
        lists[id] = list
        return ListCreate.Created(list)
    }

    private fun editList(
        id: String,
        changes: Map<String, String?>,
        at: Long,
        force: Boolean,
    ): ListEdit {
        val list = lists[id] ?: return ListEdit.NotFound
        if (list.deleted) return ListEdit.Deleted

        fun newer(key: String) = force || list.times[key]?.let { at > it } ?: true

        fun timeFor(key: String) = list.times[key]?.takeIf { it > at } ?: at
        var name = checkNotNull(list.name) { "A live list has a name" }
        var description = list.description
        val times = list.times.toMutableMap()
        var changed = false
        changes[NAME]?.takeIf { newer(NAME) }?.let {
            times[NAME] = timeFor(NAME)
            if (it != name) changed = true
            name = it
        }
        if (DESCRIPTION in changes && newer(DESCRIPTION)) {
            times[DESCRIPTION] = timeFor(DESCRIPTION)
            if (changes[DESCRIPTION] != description) changed = true
            description = changes[DESCRIPTION]
        }
        if (!changed) return ListEdit.Unchanged(list)
        list.name = name
        list.description = description
        list.times.clear()
        list.times.putAll(times)
        list.version += 1
        list.seq = ++seq
        list.updatedAt = now()
        return ListEdit.Saved(list)
    }

    private fun deleteList(id: String): ListDelete {
        val list = lists[id] ?: return ListDelete.NotFound
        if (list.deleted) return ListDelete.Unchanged(list)
        items.keys.filter { it.first == id }.forEach { items.remove(it) }
        list.name = null
        list.description = null
        list.deleted = true
        list.times.clear()
        list.version += 1
        list.seq = ++seq
        list.updatedAt = now()
        tombstonesAdded += 1
        return ListDelete.Done(list)
    }

    private fun applyList(
        change: SyncChange,
        at: Long,
    ): SyncChangeResult {
        val id = checkNotNull(change.id)

        fun result(
            outcome: String,
            error: String? = null,
            list: ServerList? = lists[id],
        ) = SyncChangeResult("list", null, id, null, outcome, error, list = list?.let { listJson(it) })
        if (change.removed == true) {
            return when (val deleted = deleteList(id)) {
                is ListDelete.Done -> result("applied", list = deleted.list)
                is ListDelete.Unchanged -> result("ignored", list = deleted.list)
                ListDelete.NotFound -> result("ignored", list = null)
            }
        }
        val fields = change.fields.orEmpty()
        // The server trims a name, and a blank description clears it.
        val trimmed =
            fields.mapValues { (key, value) ->
                val text = (value as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim()
                if (key == DESCRIPTION) text?.ifEmpty { null } else text
            }
        return when (val edit = editList(id, trimmed, at, force = false)) {
            is ListEdit.Saved -> result("applied", list = edit.list)
            is ListEdit.Unchanged -> result("ignored", list = edit.list)
            ListEdit.Deleted -> result("rejected", "list_deleted")
            // A list the device had that no row holds was deleted, and a deleted list is never made again.
            ListEdit.NotFound if change.known == true && listsPruned -> result("rejected", "list_deleted", list = null)
            ListEdit.NotFound -> {
                val name = trimmed[NAME] ?: return result("rejected", "invalid_name", list = null)
                when (val created = createList(id, name, trimmed[DESCRIPTION], at, enforceCaps = true)) {
                    is ListCreate.Created -> result("applied", list = created.list)
                    is ListCreate.Existing -> result("ignored", list = created.list)
                    ListCreate.Deleted -> result("rejected", "list_deleted", list = null)
                    ListCreate.LimitReached -> result("rejected", "list_limit_reached", list = null)
                }
            }
        }
    }

    // Games on lists

    private sealed interface ItemAdd {
        class Added(
            val item: Item,
        ) : ItemAdd

        class Present(
            val item: Item,
        ) : ItemAdd

        data object Ignored : ItemAdd

        data object ListMissing : ItemAdd

        class Full(
            val code: String,
        ) : ItemAdd
    }

    private sealed interface ItemRemove {
        class Removed(
            val item: Item,
        ) : ItemRemove

        data object Absent : ItemRemove

        data object Ignored : ItemRemove

        data object ListMissing : ItemRemove
    }

    private fun addItem(
        listId: String,
        gameId: Long,
        at: Long,
        force: Boolean,
        enforceCaps: Boolean = true,
        prunedAt: Long? = null,
    ): ItemAdd {
        val list = lists[listId]
        if (list == null || list.deleted) return ItemAdd.ListMissing
        val existing = items[listId to gameId]
        if (existing != null && !existing.removed) return ItemAdd.Present(existing)
        // An equal time is not newer, so a removal at the same time stands.
        if (!force && existing != null && at <= existing.presenceAt) return ItemAdd.Ignored
        // No row for a game the device had on the list: pruned, so a change at or before what pruning forgot is
        // ignored.
        val forgotten = prunedAt.takeIf { !force && existing == null }
        if (forgotten != null && at <= forgotten) return ItemAdd.Ignored
        if (enforceCaps && liveItemCount(listId) >= limits.gamesPerList) return ItemAdd.Full("list_full")
        if (enforceCaps &&
            items.values.count { !it.removed } >= limits.listGamesTotal
        ) {
            return ItemAdd.Full("list_items_full")
        }
        val presence = existing?.presenceAt?.takeIf { it > at } ?: at
        val item = existing ?: Item(listId, gameId, false, at, presence, 0).also { items[listId to gameId] = it }
        item.removed = false
        item.addedAt = at
        item.presenceAt = presence
        item.seq = ++seq
        return ItemAdd.Added(item)
    }

    private fun removeItem(
        listId: String,
        gameId: Long,
        at: Long,
        force: Boolean,
    ): ItemRemove {
        val list = lists[listId]
        if (list == null || list.deleted) return ItemRemove.ListMissing
        val existing = items[listId to gameId]
        if (existing == null || existing.removed) return ItemRemove.Absent
        if (!force && at <= existing.presenceAt) return ItemRemove.Ignored
        existing.removed = true
        existing.presenceAt = existing.presenceAt.takeIf { it > at } ?: at
        existing.seq = ++seq
        tombstonesAdded += 1
        return ItemRemove.Removed(existing)
    }

    private fun applyItem(
        change: SyncChange,
        at: Long,
    ): SyncChangeResult {
        val listId = checkNotNull(change.listId)
        val gameId = checkNotNull(change.igdbGameId)

        fun result(
            outcome: String,
            error: String? = null,
            item: Item? = null,
        ) = SyncChangeResult("list_item", gameId, null, listId, outcome, error, item = item?.let { itemJson(it) })
        if (change.removed == true) {
            return when (val removed = removeItem(listId, gameId, at, force = false)) {
                is ItemRemove.Removed -> result("applied", item = removed.item)
                ItemRemove.Absent, ItemRemove.Ignored -> result("ignored")
                ItemRemove.ListMissing -> result("rejected", "list_not_found")
            }
        }
        // The server asks about the game before it looks at the list.
        when (gameState(gameId)) {
            GameState.Known -> Unit
            GameState.Unknown -> return result("rejected", "game_not_found")
            GameState.Unavailable -> return result("deferred")
        }
        val prunedAt = if (change.known == true) prunedItemAt else null
        return when (val added = addItem(listId, gameId, at, force = false, prunedAt = prunedAt)) {
            is ItemAdd.Added -> result("applied", item = added.item).also { ensureGame(gameId) }
            is ItemAdd.Present -> result("ignored", item = added.item)
            ItemAdd.Ignored -> result("ignored")
            ItemAdd.ListMissing -> result("rejected", "list_not_found")
            is ItemAdd.Full -> result("rejected", added.code)
        }
    }

    // Pruning

    private fun tombstoneCount(): Int =
        entries.values.count { it.removed } + items.values.count { it.removed } + lists.values.count { it.deleted }

    /** Keeps the tombstones within [tombstoneCap]: deletes the oldest and raises the floor to the newest deleted. */
    private fun pruneAfter() {
        if (tombstonesAdded == 0) return
        tombstonesAdded = 0
        val excess = tombstoneCount() - tombstoneCap
        if (excess <= 0) return
        val oldest =
            buildList<Pair<Long, () -> Unit>> {
                entries.entries.filter { it.value.removed }.forEach { (id, entry) ->
                    add(
                        entry.seq to { entries.remove(id) },
                    )
                }
                items.entries.filter { it.value.removed }.forEach { (key, item) ->
                    add(item.seq to { items.remove(key) })
                }
                lists.entries.filter { it.value.deleted }.forEach { (id, list) ->
                    add(list.seq to { lists.remove(id) })
                }
            }.sortedBy { it.first }.take(excess)
        // What the pruned rows say is kept, before they go, and never lowered.
        val prunedSeqs = oldest.map { it.first }.toSet()
        entries.values.filter { it.removed && it.seq in prunedSeqs }.flatMap { it.times.values }.maxOrNull()?.let {
            prunedEntryAt = maxOf(prunedEntryAt ?: it, it)
        }
        items.values.filter { it.removed && it.seq in prunedSeqs }.maxOfOrNull { it.presenceAt }?.let {
            prunedItemAt = maxOf(prunedItemAt ?: it, it)
        }
        if (lists.values.any { it.deleted && it.seq in prunedSeqs }) listsPruned = true
        oldest.forEach { it.second() }
        floor = maxOf(floor, oldest.maxOf { it.first })
    }

    private companion object {
        const val DEFAULT_LIMIT = 100
        const val MAX_LIMIT = 500
        const val MAX_CHANGES = 100
        const val DEFAULT_TOMBSTONES = 1_000
        const val WISHLIST = "wishlist"
        const val PRESENCE = "present"
        const val NAME = "name"
        const val DESCRIPTION = "description"
        const val INVALID_CURSOR = "invalid_cursor"
        const val MAX_CURSOR_LENGTH = 72
        const val CURSOR_PARTS = 3
        const val MAX_GAME_ID = 9_999_999_999L
        const val MAX_NAME = 60
        const val NIL_UUID = "00000000-0000-0000-0000-000000000000"
        const val FNV_OFFSET = 1_469_598_103_934_665_603L
        const val FNV_PRIME = 1_099_511_628_211L
        const val BINDING_MASK = 0xFFFF_FFFF_FFFFL
        const val BINDING_DIGITS = 12
        const val HEX = 16
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_FORBIDDEN = 403
        const val HTTP_NOT_FOUND = 404
        const val HTTP_CONFLICT = 409
        const val HTTP_GONE = 410
        const val HTTP_TOO_LARGE = 413
        const val HTTP_UNSUPPORTED = 415
        const val HTTP_RATE_LIMITED = 429
        const val HTTP_INTERNAL = 500
        const val HTTP_BAD_GATEWAY = 502
        const val HTTP_UNAVAILABLE = 503
        val CANONICAL_NUMBER = Regex("0|[1-9][0-9]{0,18}")
        val CANONICAL_UUID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        val CHANGE_KEYS = setOf("kind", "igdb_game_id", "id", "list_id", "modified_at", "fields", "removed", "known")
        val ENTRY_FIELDS = setOf("status", "rating", "hours", "platform_id", "started_on", "finished_on", "notes")
        val LIST_FIELDS = setOf(NAME, DESCRIPTION)
    }
}
