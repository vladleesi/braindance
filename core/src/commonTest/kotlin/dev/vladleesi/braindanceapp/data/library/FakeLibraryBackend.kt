// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.testing.mockBackendClient
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.http.isSuccess
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * An in-memory stand-in for the backend's library routes: what a PATCH, DELETE, or POST would do to a game's entry, a
 * list, or a list's games, with the same answers. Tests script a failure with [intercept], hold a request with [gate],
 * and read what was sent from [seen].
 */
class FakeLibraryBackend(
    dispatcher: CoroutineDispatcher,
) {
    val seen = mutableListOf<Seen>()
    val statuses = mutableMapOf<Long, String>()
    val fields = mutableMapOf<Long, MutableMap<String, JsonPrimitive>>()

    /** The `owned_copy` of each game's entry, the one field that is an object. */
    val copies = mutableMapOf<Long, JsonObject>()
    val lists = linkedMapOf<String, MutableMap<String, String?>>()
    val members = mutableMapOf<String, MutableSet<Long>>()

    /**
     * The version of each list, 1 until something changes it. A PATCH that changes a field takes the next number, and a
     * PATCH that changes nothing leaves it, as the backend's writes do. `If-Match` on a PATCH must name it.
     */
    val listVersions = mutableMapOf<String, Long>()

    /**
     * Requests whose text starts with a key here are applied, then answered with a lost connection once. The client's
     * own retry is sent again and finds the effect already there, so a PATCH with `If-Match` gets a 412.
     */
    val loseAnswerOnce = mutableSetOf<String>()

    /**
     * The `added_at` a shelf shows for a game, as the server writes it: an instant with six fraction digits. A game
     * without one has [SERVER_ADDED_AT]. Set one to tell the dates of two reads apart.
     */
    val shelfAddedAt = mutableMapOf<Long, String>()

    /** The `added_at` a list shows for a game, keyed by the list's id and the game's, as [shelfAddedAt] does. */
    val listAddedAt = mutableMapOf<Pair<String, Long>, String>()

    /** What all lists may hold together, as the overview says: set another number to tell the limits apart. */
    var listGamesTotal = 5000

    /** While false, the overview comes without a validator, as behind a proxy that drops the header. */
    var overviewHasValidator = true

    /** Called first for every request. A non-null answer replaces the fake's own. */
    var intercept: (Seen) -> Reply? = { null }

    /** Holds requests whose text starts with the key until the gate completes. */
    val gates = mutableMapOf<String, CompletableDeferred<Unit>>()

    /**
     * Holds the answer to requests whose text starts with the key until the gate completes. The request has been
     * handled by then, so the server already shows its effect while the client still waits.
     */
    val answerGates = mutableMapOf<String, CompletableDeferred<Unit>>()

    /** The validator of the overview. Every write moves it, as the server's `library_seq` does. */
    var etag = 1

    /**
     * The version of each game's entry. A write sets the next number of the one counter, so a version never repeats. An
     * entry a test put in [statuses] directly gets its first version when something asks for it.
     */
    private val versions = mutableMapOf<Long, Long>()
    private var lastVersion = 0L
    private var redated = 0

    /** A date later than every default, as the server writes it for a row it dates again: six fraction digits. */
    private fun nextAddedAt(): String {
        redated += 1
        return "2026-12-17T00:00:${redated.toString().padStart(2, '0')}.654321Z"
    }

    val remote: LibraryRemote =
        LibraryRemote(
            mockBackendClient(dispatcher) { request ->
                val call = request.toSeen()
                seen += call
                gates.entries
                    .firstOrNull { call.toString().startsWith(it.key) }
                    ?.value
                    ?.await()
                val reply =
                    try {
                        // A client that loops would never let a test finish: past the cap every answer is an error.
                        if (seen.size > REQUEST_CAP) {
                            error(HttpStatusCode.InternalServerError, "request_cap")
                        } else {
                            intercept(call) ?: answer(call, request)
                        }
                    } catch (error: LostAnswer) {
                        throw IOException("The answer was lost", error)
                    }
                if (call.method != "GET" && reply.status.isSuccess()) etag += 1
                loseAnswerOnce.firstOrNull { call.toString().startsWith(it) }?.let {
                    loseAnswerOnce.remove(it)
                    throw IOException("The answer was lost")
                }
                answerGates.entries
                    .firstOrNull { call.toString().startsWith(it.key) }
                    ?.value
                    ?.await()
                respond(
                    reply.body,
                    reply.status,
                    headersOf(
                        HttpHeaders.ContentType to listOf("application/json"),
                        *reply.headers.map { (name, value) -> name to listOf(value) }.toTypedArray(),
                    ),
                )
            },
        )

    fun requestsLike(prefix: String): List<Seen> = seen.filter { it.toString().startsWith(prefix) }

    private fun answer(
        call: Seen,
        request: HttpRequestData,
    ): Reply {
        val parts = call.path.split('/')
        // v1/me/library/{id}, v1/me/games/{id}, v1/me/lists[/{id}[/games[/{gameId}]]], v1/me/library/overview
        val id = parts.getOrNull(3)
        return when {
            call.path == "v1/me/library/overview" -> overview()
            call.path == "v1/me/library" && call.method == "GET" -> shelf(call.query)
            parts[2] == "library" && call.method == "PATCH" -> save(id!!.toLong(), call)
            parts[2] == "library" && call.method == "DELETE" -> removeEntry(id!!.toLong(), call)
            parts[2] == "library" && call.method == "GET" -> readEntry(id!!.toLong())
            parts[2] == "games" -> gameState(id!!.toLong())
            parts[2] == "lists" -> listRoute(call, parts)
            else -> error("Unexpected request $call ${request.method}")
        }
    }

    /**
     * Another device changes the game's entry: it takes [status], and a new version, with no request seen here. The
     * fields stay. A game that was not in the library is created.
     */
    fun changedElsewhere(
        gameId: Long,
        status: String,
    ) {
        write(gameId, status, JsonObject(emptyMap()))
        etag += 1
    }

    /**
     * Another device removes the game's entry with no request seen here. Its fields go and the removal gets a version
     * of its own, as a request of this client would leave it.
     */
    fun removedElsewhere(gameId: Long) {
        statuses.remove(gameId)
        clearFields(gameId)
        lastVersion += 1
        versions[gameId] = lastVersion
        etag += 1
    }

    /** Another device changes the list: each field given is set, and a change takes the next version. */
    fun listChangedElsewhere(
        listId: String,
        name: String? = null,
        description: String? = null,
        isPublic: Boolean? = null,
    ) {
        val list = lists.getValue(listId)
        change(listId) {
            name?.let { list["name"] = it }
            description?.let { list["description"] = it }
            isPublic?.let { list["public"] = it.toString() }
        }
        etag += 1
    }

    /** The version of the list now. */
    fun versionOfList(listId: String): Long = listVersions[listId] ?: 1L

    /** Runs [edit] on the list and takes the next version when it changed anything. */
    private fun change(
        listId: String,
        edit: () -> Unit,
    ) {
        val before = lists.getValue(listId).toMap()
        edit()
        if (lists.getValue(listId) != before) listVersions[listId] = versionOfList(listId) + 1
    }

    /** The version of the game's entry now, or null when it is not in the library. */
    fun versionOf(gameId: Long): Long? = if (gameId in statuses) versions.getOrPut(gameId) { ++lastVersion } else null

    private fun save(
        gameId: Long,
        call: Seen,
    ): Reply {
        val exists = gameId in statuses
        // The order of the backend's LibraryStore.write: the entry must not exist for `If-None-Match: *`, and it must
        // have the version `If-Match` names, which a missing entry never does.
        val createOnlyFailed = call.ifNoneMatch == "*" && exists
        if (createOnlyFailed || isStale(call.ifMatch, gameId)) return preconditionFailed(gameId)
        val body = call.body!!
        // A change without a status keeps the one the entry has, and a new entry needs one.
        val status =
            body["status"]?.jsonPrimitive?.content ?: statuses[gameId]
                ?: return error(HttpStatusCode.BadRequest, "status_required")
        val created = write(gameId, status, body)
        return Reply(if (created) HttpStatusCode.Created else HttpStatusCode.OK, entryJson(gameId))
    }

    /** Applies a write and returns whether it created the entry. */
    private fun write(
        gameId: Long,
        status: String,
        body: JsonObject,
    ): Boolean {
        lastVersion += 1
        versions[gameId] = lastVersion
        val created = gameId !in statuses
        // The server dates an entry again when the game enters the library, comes back after a removal, or crosses
        // between the collection and the wishlist (LibrarySync.kt in the backend).
        val crossed = !created && (statuses[gameId] == "wishlist") != (status == "wishlist")
        val datedAgain = created || crossed
        if (datedAgain) shelfAddedAt[gameId] = nextAddedAt()
        statuses[gameId] = status
        val kept = fields.getOrPut(gameId) { mutableMapOf() }
        for ((name, value) in body) {
            when {
                name == "status" -> Unit
                name == "owned_copy" ->
                    if (value is JsonNull) {
                        copies.remove(gameId)
                    } else {
                        copies[gameId] =
                            value.jsonObject
                    }
                value is JsonNull -> kept.remove(name)
                else -> kept[name] = value.jsonPrimitive
            }
        }
        return created
    }

    /** Whether an `If-Match` names a version the entry does not have. One that cannot be read never matches. */
    private fun isStale(
        ifMatch: String?,
        gameId: Long,
    ): Boolean {
        val wanted = ifMatch ?: return false
        val current = versionOf(gameId)
        return wanted.removeSurrounding("\"").toLongOrNull() != current
    }

    /** 412 with the entry's current version as its ETag, as the backend answers a refused precondition. */
    private fun preconditionFailed(gameId: Long): Reply =
        error(HttpStatusCode.PreconditionFailed, "precondition_failed").let { refused ->
            val current = versionOf(gameId)
            if (current == null) refused else refused.copy(headers = mapOf(HttpHeaders.ETag to "\"$current\""))
        }

    private fun entryJson(gameId: Long): String {
        val copy = copies[gameId]?.let { ""","owned_copy":$it""" }.orEmpty()
        val extra = fields[gameId].orEmpty().entries.joinToString("") { (name, value) -> ""","$name":$value""" } + copy
        return """{"igdb_game_id":$gameId,"status":"${statuses[gameId]}","removed":false,""" +
            """"version":${versionOf(gameId)},"added_at":"${shelfAddedAt[gameId] ?: SERVER_ADDED_AT}",""" +
            """"updated_at":"2026-12-01T00:00:00Z"$extra}"""
    }

    private class Page<T>(
        val items: List<T>,
        /** The `next_cursor` of the answer, as JSON. */
        val next: String,
    )

    /**
     * The part of [rows] that `limit` and `cursor` ask for, as the server pages: 50 without a limit, and a cursor that
     * any other limit can continue from.
     */
    private fun <T> pageOf(
        rows: List<T>,
        params: Map<String, String>,
    ): Page<T> {
        val from = params["cursor"]?.toInt() ?: 0
        val until = from + (params["limit"]?.toInt() ?: SERVER_PAGE_SIZE)
        val next = if (until < rows.size) "\"$until\"" else "null"
        return Page(rows.drop(from).take(until - from), next)
    }

    private fun parameters(query: String): Map<String, String> =
        query
            .split('&')
            .filter { '=' in it }
            .associate { it.substringBefore('=') to it.substringAfter('=') }

    private fun shelf(query: String): Reply {
        val params = parameters(query)
        val wishlist = params["shelf"] == "wishlist"
        val status = params["status"]
        val matching =
            statuses.entries
                .filter { (it.value == "wishlist") == wishlist && (status == null || it.value == status) }
                .sortedBy { it.key }
        val page = pageOf(matching, params)
        val items =
            page.items.joinToString(",") { (gameId, shown) ->
                val added = shelfAddedAt[gameId] ?: SERVER_ADDED_AT
                """{"igdb_game_id":$gameId,"status":"$shown","added_at":"$added","version":1,""" +
                    """"game":{"name":"Game $gameId","adult":false}}"""
            }
        return Reply(HttpStatusCode.OK, """{"items":[$items],"total":${matching.size},"next_cursor":${page.next}}""")
    }

    /** Answers 404 for a missing entry before it looks at `If-Match`, as the backend's `LibraryStore.remove` does. */
    private fun removeEntry(
        gameId: Long,
        call: Seen,
    ): Reply {
        if (gameId !in statuses) return notFound("not_found")
        if (isStale(call.ifMatch, gameId)) return preconditionFailed(gameId)
        statuses.remove(gameId)
        clearFields(gameId)
        // The removal leaves a tombstone with a version of its own, so a game that comes back is never at an old one.
        lastVersion += 1
        versions[gameId] = lastVersion
        return Reply(HttpStatusCode.NoContent, "")
    }

    private fun clearFields(gameId: Long) {
        fields.remove(gameId)
        copies.remove(gameId)
    }

    private fun readEntry(gameId: Long): Reply =
        if (gameId in statuses) Reply(HttpStatusCode.OK, entryJson(gameId)) else notFound("not_found")

    private fun gameState(gameId: Long): Reply {
        val version = versionOf(gameId)
        val shown = fields[gameId].orEmpty().filterKeys { it in STATE_FIELDS }
        val extra = shown.entries.joinToString("") { (name, value) -> ""","$name":$value""" }
        val entry =
            statuses[gameId]?.let {
                val added = shelfAddedAt[gameId] ?: SERVER_ADDED_AT
                """{"status":"$it","added_at":"$added","version":$version$extra}"""
            } ?: "null"
        val ids = members.filterValues { gameId in it }.keys.joinToString(",") { "\"$it\"" }
        return Reply(HttpStatusCode.OK, """{"entry":$entry,"list_ids":[$ids]}""")
    }

    private fun overview(): Reply {
        val perStatus = listOf("playing", "completed", "backlog", "paused", "dropped")
        val counts = perStatus.associateWith { status -> statuses.values.count { it == status } }
        val shown =
            lists.entries.joinToString(",") { (listId, list) ->
                """{"id":"$listId","name":${quoted(list["name"])},"description":${quoted(list["description"])},""" +
                    """"game_count":${members[listId].orEmpty().size},"public":${list["public"] == "true"},""" +
                    """"deleted":false,"version":${versionOfList(listId)},""" +
                    """"created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z","covers":[]}"""
            }
        val total = counts.values.sum()
        return Reply(
            HttpStatusCode.OK,
            """{"collection":{"total":$total,"playing":${counts["playing"]},"completed":${counts["completed"]},""" +
                """"backlog":${counts["backlog"]},"paused":${counts["paused"]},"dropped":${counts["dropped"]}},""" +
                """"wishlist":${statuses.values.count { it == "wishlist" }},"lists":[$shown],""" +
                """"limits":{"games":5000,"lists":50,"games_per_list":500,"list_games_total":$listGamesTotal}}""",
            if (overviewHasValidator) mapOf(HttpHeaders.ETag to "\"s$etag\"") else emptyMap(),
        )
    }

    private fun listRoute(
        call: Seen,
        parts: List<String>,
    ): Reply {
        val listId = parts.getOrNull(3)
        return when {
            listId == null && call.method == "POST" -> {
                val body = call.body!!
                val newId = body.getValue("id").jsonPrimitive.content
                val existed = newId in lists
                lists.getOrPut(newId) {
                    mutableMapOf(
                        "name" to body.getValue("name").jsonPrimitive.content,
                        "description" to body["description"]?.textOrNull(),
                        "public" to (body["public"]?.jsonPrimitive?.content ?: "false"),
                    )
                }
                Reply(if (existed) HttpStatusCode.OK else HttpStatusCode.Created, listJson(newId))
            }
            listId != null && listId !in lists -> notFound("list_not_found")
            parts.size == 4 && call.method == "PATCH" -> {
                val list = lists.getValue(listId!!)
                val named = call.ifMatch?.removeSurrounding("\"")?.toLongOrNull()
                if (call.ifMatch != null && named != versionOfList(listId)) {
                    return error(HttpStatusCode.PreconditionFailed, "precondition_failed")
                        .copy(headers = mapOf(HttpHeaders.ETag to "\"${versionOfList(listId)}\""))
                }
                val body = call.body!!
                change(listId) {
                    body["name"]?.let { list["name"] = it.jsonPrimitive.content }
                    body["description"]?.let { list["description"] = it.textOrNull() }
                    body["public"]?.let { list["public"] = it.jsonPrimitive.content }
                }
                Reply(HttpStatusCode.OK, listJson(listId))
            }
            parts.size == 4 && call.method == "DELETE" -> {
                lists.remove(listId)
                members.remove(listId)
                Reply(HttpStatusCode.NoContent, "")
            }
            parts.size == 5 && call.method == "GET" -> {
                val page = pageOf(members[listId].orEmpty().sorted(), parameters(call.query))
                val items =
                    page.items.joinToString(",") { gameId ->
                        val shown = statuses[gameId]?.let { "\"$it\"" } ?: "null"
                        val added = listAddedAt[listId!! to gameId] ?: SERVER_ADDED_AT
                        """{"igdb_game_id":$gameId,"added_at":"$added","library_status":$shown,""" +
                            """"game":{"name":"Game $gameId","adult":false}}"""
                    }
                Reply(
                    HttpStatusCode.OK,
                    """{"list":${listJson(
                        listId!!,
                    )},"items":[$items],"total":${members[listId].orEmpty().size},"next_cursor":${page.next}}""",
                )
            }
            parts.size == 5 && call.method == "POST" -> {
                val gameId =
                    call.body!!
                        .getValue("igdb_game_id")
                        .jsonPrimitive.content
                        .toLong()
                val added = members.getOrPut(listId!!) { mutableSetOf() }.add(gameId)
                // A game added again after a removal has a new date (LibraryListOps.kt in the backend).
                if (added) listAddedAt[listId to gameId] = nextAddedAt()
                Reply(
                    if (added) HttpStatusCode.Created else HttpStatusCode.OK,
                    """{"list_id":"$listId","igdb_game_id":$gameId,""" +
                        """"added_at":"${listAddedAt[listId to gameId] ?: SERVER_ADDED_AT}",""" +
                        """"removed":false,"game_count":${members.getValue(listId).size}}""",
                )
            }
            parts.size == 6 && call.method == "DELETE" -> {
                members[listId]?.remove(parts[5].toLong())
                listAddedAt.remove(listId!! to parts[5].toLong())
                Reply(HttpStatusCode.NoContent, "")
            }
            else -> error("Unexpected list request $call")
        }
    }

    private fun listJson(listId: String): String {
        val list = lists.getValue(listId)
        return """{"id":"$listId","name":${quoted(list["name"])},"description":${quoted(list["description"])},""" +
            """"game_count":${members[listId].orEmpty().size},"public":${list["public"] == "true"},""" +
            """"deleted":false,"version":${versionOfList(listId)},""" +
            """"created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z"}"""
    }

    private fun notFound(code: String) = error(HttpStatusCode.NotFound, code)

    /** A JSON string, escaped, or `null`. */
    private fun quoted(text: String?): String = text?.let { JsonPrimitive(it).toString() } ?: "null"

    /** The text of a JSON string, or null for a JSON null, which clears a field. */
    private fun JsonElement.textOrNull(): String? = if (this is JsonNull) null else jsonPrimitive.content

    /** Thrown by an [intercept] to lose the answer, as a dropped connection does. */
    class LostAnswer : Exception()

    companion object {
        /** The server's own shape: the day a game was added, 23:30 UTC, with the six fraction digits it writes. */
        const val SERVER_ADDED_AT = "2026-12-14T23:30:00.123456Z"

        /** How many games the server puts on a page that asks for no number. */
        private const val SERVER_PAGE_SIZE = 50

        /** More requests than any test needs. A repository that keeps sending past it is looping. */
        const val REQUEST_CAP = 60

        /** The fields of an entry that a game's state carries too. */
        private val STATE_FIELDS = setOf("rating", "hours", "platform_id")

        fun error(
            status: HttpStatusCode,
            code: String,
        ) = Reply(status, """{"error":{"code":"$code","message":"m","request_id":"r"}}""")
    }
}

private fun HttpRequestData.toSeen(): Seen {
    val text = (body as? TextContent)?.text
    return Seen(
        method = method.value,
        path = url.encodedPath.trimStart('/'),
        query = url.encodedQuery,
        body = text?.let { Json.parseToJsonElement(it).jsonObject },
        ifMatch = headers[HttpHeaders.IfMatch],
        ifNoneMatch = headers[HttpHeaders.IfNoneMatch],
    )
}
