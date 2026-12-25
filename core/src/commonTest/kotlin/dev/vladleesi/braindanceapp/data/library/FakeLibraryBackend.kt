// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.testing.mockBackendClient
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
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
    val lists = linkedMapOf<String, MutableMap<String, String?>>()
    val members = mutableMapOf<String, MutableSet<Long>>()

    /**
     * The `added_at` a shelf shows for a game, as the server writes it: an instant with six fraction digits. A game
     * without one has [SERVER_ADDED_AT]. Set one to tell the dates of two reads apart.
     */
    val shelfAddedAt = mutableMapOf<Long, String>()

    /** The `added_at` a list shows for a game, keyed by the list's id and the game's, as [shelfAddedAt] does. */
    val listAddedAt = mutableMapOf<Pair<String, Long>, String>()

    /** What all lists may hold together, as the overview says: set another number to tell the limits apart. */
    var listGamesTotal = 5000

    /** Called first for every request. A non-null answer replaces the fake's own. */
    var intercept: (Seen) -> Reply? = { null }

    /** Holds requests whose text starts with the key until the gate completes. */
    val gates = mutableMapOf<String, CompletableDeferred<Unit>>()

    /**
     * Holds the answer to requests whose text starts with the key until the gate completes. The request has been
     * handled by then, so the server already shows its effect while the client still waits.
     */
    val answerGates = mutableMapOf<String, CompletableDeferred<Unit>>()
    var etag = 1
    private var version = 0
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
                        intercept(call) ?: answer(call, request)
                    } catch (error: LostAnswer) {
                        throw IOException("The answer was lost", error)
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
            parts[2] == "library" && call.method == "PATCH" -> save(id!!.toLong(), call.body!!)
            parts[2] == "library" && call.method == "DELETE" -> removeEntry(id!!.toLong())
            parts[2] == "library" && call.method == "GET" -> readEntry(id!!.toLong())
            parts[2] == "games" -> gameState(id!!.toLong())
            parts[2] == "lists" -> listRoute(call, parts)
            else -> error("Unexpected request $call ${request.method}")
        }
    }

    private fun save(
        gameId: Long,
        body: JsonObject,
    ): Reply {
        version += 1
        val created = gameId !in statuses
        val status = body.getValue("status").jsonPrimitive.content
        // The server dates an entry again when the game enters the library, comes back after a removal, or crosses
        // between the collection and the wishlist (LibrarySync.kt in the backend).
        val crossed = !created && (statuses[gameId] == "wishlist") != (status == "wishlist")
        val datedAgain = created || crossed
        if (datedAgain) shelfAddedAt[gameId] = nextAddedAt()
        statuses[gameId] = status
        val kept = fields.getOrPut(gameId) { mutableMapOf() }
        for ((name, value) in body) if (name != "status") kept[name] = value.jsonPrimitive
        return Reply(if (created) HttpStatusCode.Created else HttpStatusCode.OK, entryJson(gameId))
    }

    private fun entryJson(gameId: Long): String {
        val extra = fields[gameId].orEmpty().entries.joinToString("") { (name, value) -> ""","$name":$value""" }
        return """{"igdb_game_id":$gameId,"status":"${statuses[gameId]}","removed":false,"version":$version,""" +
            """"added_at":"${shelfAddedAt[gameId] ?: SERVER_ADDED_AT}","updated_at":"2026-12-01T00:00:00Z"$extra}"""
    }

    private fun shelf(query: String): Reply {
        val params =
            query
                .split(
                    '&',
                ).filter { '=' in it }
                .associate { it.substringBefore('=') to it.substringAfter('=') }
        val wishlist = params["shelf"] == "wishlist"
        val status = params["status"]
        val matching =
            statuses.entries
                .filter { (it.value == "wishlist") == wishlist && (status == null || it.value == status) }
                .sortedBy { it.key }
        val items =
            matching.joinToString(",") { (gameId, shown) ->
                val added = shelfAddedAt[gameId] ?: SERVER_ADDED_AT
                """{"igdb_game_id":$gameId,"status":"$shown","added_at":"$added","version":1,""" +
                    """"game":{"name":"Game $gameId","adult":false}}"""
            }
        return Reply(HttpStatusCode.OK, """{"items":[$items],"total":${matching.size},"next_cursor":null}""")
    }

    private fun removeEntry(gameId: Long): Reply {
        if (statuses.remove(gameId) == null) return notFound("not_found")
        fields.remove(gameId)
        return Reply(HttpStatusCode.NoContent, "")
    }

    private fun readEntry(gameId: Long): Reply =
        if (gameId in statuses) Reply(HttpStatusCode.OK, entryJson(gameId)) else notFound("not_found")

    private fun gameState(gameId: Long): Reply {
        val entry =
            statuses[gameId]?.let {
                """{"status":"$it","added_at":"${shelfAddedAt[gameId] ?: SERVER_ADDED_AT}","version":$version}"""
            } ?: "null"
        val ids = members.filterValues { gameId in it }.keys.joinToString(",") { "\"$it\"" }
        return Reply(HttpStatusCode.OK, """{"entry":$entry,"list_ids":[$ids]}""")
    }

    private fun overview(): Reply {
        val perStatus = listOf("playing", "completed", "backlog", "paused", "dropped")
        val counts = perStatus.associateWith { status -> statuses.values.count { it == status } }
        val shown =
            lists.entries.joinToString(",") { (listId, list) ->
                val description = list["description"]?.let { "\"$it\"" } ?: "null"
                """{"id":"$listId","name":"${list["name"]}","description":$description,""" +
                    """"game_count":${members[listId].orEmpty().size},"public":${list["public"] == "true"},""" +
                    """"deleted":false,"version":1,""" +
                    """"created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z","covers":[]}"""
            }
        val total = counts.values.sum()
        return Reply(
            HttpStatusCode.OK,
            """{"collection":{"total":$total,"playing":${counts["playing"]},"completed":${counts["completed"]},""" +
                """"backlog":${counts["backlog"]},"paused":${counts["paused"]},"dropped":${counts["dropped"]}},""" +
                """"wishlist":${statuses.values.count { it == "wishlist" }},"lists":[$shown],""" +
                """"limits":{"games":5000,"lists":50,"games_per_list":500,"list_games_total":$listGamesTotal}}""",
            mapOf(HttpHeaders.ETag to "\"s$etag\""),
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
                        "description" to body["description"]?.jsonPrimitive?.content,
                        "public" to (body["public"]?.jsonPrimitive?.content ?: "false"),
                    )
                }
                Reply(if (existed) HttpStatusCode.OK else HttpStatusCode.Created, listJson(newId))
            }
            listId != null && listId !in lists -> notFound("list_not_found")
            parts.size == 4 && call.method == "PATCH" -> {
                val list = lists.getValue(listId!!)
                call.body!!["name"]?.let { list["name"] = it.jsonPrimitive.content }
                call.body["public"]?.let { list["public"] = it.jsonPrimitive.content }
                Reply(HttpStatusCode.OK, listJson(listId))
            }
            parts.size == 4 && call.method == "DELETE" -> {
                lists.remove(listId)
                members.remove(listId)
                Reply(HttpStatusCode.NoContent, "")
            }
            parts.size == 5 && call.method == "GET" -> {
                val items =
                    members[listId].orEmpty().sorted().joinToString(",") { gameId ->
                        val shown = statuses[gameId]?.let { "\"$it\"" } ?: "null"
                        val added = listAddedAt[listId!! to gameId] ?: SERVER_ADDED_AT
                        """{"igdb_game_id":$gameId,"added_at":"$added","library_status":$shown,""" +
                            """"game":{"name":"Game $gameId","adult":false}}"""
                    }
                Reply(
                    HttpStatusCode.OK,
                    """{"list":${listJson(
                        listId!!,
                    )},"items":[$items],"total":${members[listId].orEmpty().size},"next_cursor":null}""",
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
        val description = list["description"]?.let { "\"$it\"" } ?: "null"
        return """{"id":"$listId","name":"${list["name"]}","description":$description,""" +
            """"game_count":${members[listId].orEmpty().size},"public":${list["public"] == "true"},""" +
            """"deleted":false,"version":1,""" +
            """"created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z"}"""
    }

    private fun notFound(code: String) = error(HttpStatusCode.NotFound, code)

    /** Thrown by an [intercept] to lose the answer, as a dropped connection does. */
    class LostAnswer : Exception()

    companion object {
        /** The server's own shape: the day a game was added, 23:30 UTC, with the six fraction digits it writes. */
        const val SERVER_ADDED_AT = "2026-12-14T23:30:00.123456Z"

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
    )
}
