// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.auth.AccessTokenSource
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.time.Duration

/** What the fake server does with one batch. Unless it says so, a batch that is not answered saves nothing. */
internal sealed interface Batch {
    /** Saves the rows and answers. */
    data object Save : Batch

    /** Saves the rows, then the connection drops before the answer arrives. */
    data object SaveAndDrop : Batch

    /** Saves the rows, then answers with a body nobody can read. */
    data object SaveAndGarble : Batch

    /** Saves the rows and answers with what [change] makes of the answer. */
    class SaveAndAnswer(
        val change: (String) -> String,
    ) : Batch

    /** Saves the rows, then answers once [gate] completes. */
    class SaveThenHold(
        val gate: CompletableDeferred<Unit>,
    ) : Batch

    class Refuse(
        val status: HttpStatusCode,
        val code: String,
        val retryAfter: String? = null,
    ) : Batch

    /** Waits for [gate], then does [then]. */
    class Hold(
        val gate: CompletableDeferred<Unit>,
        val then: Batch = Save,
    ) : Batch
}

/** What the fake server does with one request to find games. */
internal sealed interface Lookup {
    data object Answer : Lookup

    /** Every row is answered `unavailable`. */
    data object NoneAvailable : Lookup

    data object Drop : Lookup

    class Refuse(
        val status: HttpStatusCode,
        val code: String,
        val retryAfter: String? = null,
    ) : Lookup

    /** Waits for [gate], then does [then]. */
    class Hold(
        val gate: CompletableDeferred<Unit>,
        val then: Lookup = Answer,
    ) : Lookup

    /** Does [then] once the request has [took] this long. */
    class Slow(
        val took: Duration,
        val then: Lookup,
    ) : Lookup
}

/** What the fake server does with one request of an undo. */
internal sealed interface Undo {
    data object Answer : Undo

    /** Takes the games back, then the connection drops before the answer arrives. */
    data object TakeAndDrop : Undo

    class Refuse(
        val status: HttpStatusCode,
        val code: String,
        val retryAfter: String? = null,
    ) : Undo

    /** Waits for [gate], then does [then]. */
    class Hold(
        val gate: CompletableDeferred<Unit>,
        val then: Undo = Answer,
    ) : Undo
}

/** One request to find games, as it arrived: each row as its game number and title. */
internal data class SentLookup(
    val token: String,
    val rows: List<Pair<Long?, String?>>,
)

/** One request for a batch, as it arrived. */
internal data class SentBatch(
    val token: String,
    val importId: String,
    val startedAt: String,
    val source: String,
    val mode: String,
    val ids: List<Long>,
    val statuses: List<String>,
    val fromWishlist: List<Long>,
    /** The rows as sent, and the size of the whole request. */
    val rows: List<JsonObject>,
    val bytes: Int,
)

/**
 * A stand-in for the routes the import uses, with one library per account. [batches] says what happens to each batch
 * in turn, and [Batch.Save] to every one after them.
 */
internal class ImportServer {
    val sent = mutableListOf<SentBatch>()

    /** Every request's method, path and token, in order. */
    val requests = mutableListOf<String>()
    val batches = ArrayDeque<Batch>()

    /**
     * The catalogue knows `Game 7` as game 7, offers 7 and 1007 for `Twin 7`, fails once for `Flaky 7` and knows no
     * other title. A game number is found unless it is in [unknownIds].
     */
    val lookups = mutableListOf<SentLookup>()
    val lookupQueue = ArrayDeque<Lookup>()
    val unknownIds = mutableSetOf<Long>()
    private val failedOnce = mutableSetOf<String>()

    /** Has every `Flaky` title fail once more, and nothing planned for the next requests. */
    fun forgetLookups() {
        failedOnce.clear()
        lookupQueue.clear()
    }

    /** While false the server is an older one, which cannot find games. */
    var canMatch = true
    private val libraries = mutableMapOf<String, MutableMap<Long, String>>()

    /** The results each import gave each game, so a repeat gets the same ones. */
    private val records = mutableMapOf<String, LinkedHashMap<Long, String>>()

    /** What happens to each request of an undo in turn, and [Undo.Answer] to every one after them. */
    val undos = ArrayDeque<Undo>()
    var undoPerCall = 500

    /** While null the server offers no undo. */
    var undoUntil: String? = "2027-01-05T10:00:00Z"
    private val given = mutableMapOf<String, MutableMap<Long, Pair<String?, String>>>()
    private val takenBack = mutableMapOf<String, MutableMap<Long, Boolean>>()

    var now = "2026-12-29T10:00:00Z"
    var open = true
    var importsAnswer: HttpStatusCode? = null
    var standingsFail = false

    /** How many more reads of standings are answered before the reads fail. */
    var standingsLeft = Int.MAX_VALUE

    /** While set, a change of one game is saved at once and answered only once it completes. */
    var entryGate: CompletableDeferred<Unit>? = null

    /** The same for the changes of one game, so that two changes can answer in either order. */
    val entryGates = mutableMapOf<Long, CompletableDeferred<Unit>>()

    /** While set, the sign-out of every device answers only once it completes. */
    var signOutEverywhereGate: CompletableDeferred<Unit>? = null

    /** While set, a read of one game answers only once it completes. */
    var gameStateGate: CompletableDeferred<Unit>? = null

    /** While set, the shelf answers only once it completes. */
    var shelfGate: CompletableDeferred<Unit>? = null

    /** While set, a read of a shelf is refused. */
    var shelfFails = false

    /** While set, the overview answers only once it completes. */
    var overviewGate: CompletableDeferred<Unit>? = null

    /** While set, a read of the overview is refused. */
    var overviewFails = false

    /** How many reads of standings are answered before [standingsGate] holds one. */
    var standingsBeforeGate = 0

    /** Holds the answer to the next read of standings, or of the profile, until it completes. */
    var standingsGate: CompletableDeferred<Unit>? = null
    var profileGate: CompletableDeferred<Unit>? = null
    var platformListFails = false

    /** Holds the answer to the next list of a platform until it completes. */
    var platformListGate: CompletableDeferred<Unit>? = null
    var allTimeFails = false

    /** Games the server puts off (`deferred`), once each. */
    val deferOnce = mutableSetOf<Long>()
    var profile: String? =
        """{"handle":"ann","display_name":null,"bio":null,"public_profile":true,""" +
            """"show_games":true,"show_wishlist":true,"hidden":false}"""

    fun library(user: String): MutableMap<Long, String> = libraries.getOrPut("token-$user") { mutableMapOf() }

    fun client(
        dispatcher: CoroutineDispatcher,
        tokens: () -> AccessTokenSource,
    ): HttpClient = mockBackendClient(dispatcher, auth = { this.tokens = { tokens() } }) { request -> answer(request) }

    private suspend fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
        val path = request.url.encodedPath.trimStart('/')
        val token = request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ").orEmpty()
        requests += "${request.method.value} $path $token".trim()
        return when (path) {
            // A session that was revoked refreshes no more.
            "v1/auth/refresh" -> error(HttpStatusCode.Unauthorized, "unauthorized")
            "v1/me/library/imports" -> imports(token)
            "v1/me/library/imports/undo" -> undo(request, token)
            "v1/me/library/imports/games" -> save(request, token)
            "v1/me/library/imports/match" -> match(request, token)
            "v1/me/library/standings" -> {
                val gate = if (standingsBeforeGate-- > 0) null else standingsGate.also { standingsGate = null }
                standings(request, token).also { gate?.await() }
            }
            "v1/me/library/overview" -> {
                overviewGate?.await()
                if (overviewFails) {
                    error(HttpStatusCode.BadRequest, "invalid_parameter")
                } else {
                    overview(token, request.headers[HttpHeaders.IfNoneMatch])
                }
            }
            "v1/me/library" -> {
                shelfGate?.await()
                if (shelfFails) error(HttpStatusCode.BadRequest, "invalid_parameter") else shelf(token)
            }
            "v1/auth/logout" -> respondJson("{}")
            "v1/auth/logout-all" -> {
                signOutEverywhereGate?.await()
                respondJson("{}")
            }
            "v1/me/profile" -> {
                val gate = profileGate.also { profileGate = null }
                val answer = profile?.let { respondJson(it) } ?: error(HttpStatusCode.InternalServerError, "oops")
                answer.also { gate?.await() }
            }
            "v1/games/popular" -> {
                val gate = platformListGate.also { platformListGate = null }
                val answer = cards(1..24, platformListFails)
                gate?.await()
                answer
            }
            "v1/games/all-time" -> cards(501..540, allTimeFails)
            "v1/games/search" -> search(request)
            else ->
                when {
                    path.startsWith("v1/me/games/") -> {
                        val gate = gameStateGate
                        gameState(token, path.substringAfterLast('/').toLong()).also { gate?.await() }
                    }
                    path.startsWith("v1/me/library/") && request.method == HttpMethod.Patch ->
                        change(request, token, path.substringAfterLast('/').toLong())
                    path.startsWith("v1/me/library/") && request.method == HttpMethod.Get ->
                        readEntry(token, path.substringAfterLast('/').toLong())
                    path.startsWith("v1/me/library/") && request.method == HttpMethod.Delete -> {
                        libraries[token]?.remove(path.substringAfterLast('/').toLong())
                        respond("", HttpStatusCode.NoContent)
                    }
                    else -> error(HttpStatusCode.NotFound, "not_found")
                }
        }
    }

    private fun MockRequestHandleScope.gameState(
        token: String,
        gameId: Long,
    ): HttpResponseData {
        val entry =
            libraries[token]?.get(gameId)?.let {
                """{"status":"$it","added_at":"2026-12-29T10:00:00.000000Z","version":1}"""
            }
        return respondJson("""{"entry":$entry,"list_ids":[]}""")
    }

    /** A change the player makes on one game, outside the import. */
    private suspend fun MockRequestHandleScope.change(
        request: HttpRequestData,
        token: String,
        gameId: Long,
    ): HttpResponseData {
        val status = Json.parseToJsonElement((request.body as TextContent).text).jsonObject.text("status")
        libraries.getOrPut(token) { mutableMapOf() }[gameId] = status
        (entryGates[gameId] ?: entryGate)?.await()
        return respondJson(entry(gameId, status, version = 2))
    }

    private fun MockRequestHandleScope.readEntry(
        token: String,
        gameId: Long,
    ): HttpResponseData {
        val status = libraries[token]?.get(gameId) ?: return error(HttpStatusCode.NotFound, "not_found")
        return respondJson(entry(gameId, status, version = 1))
    }

    private fun entry(
        gameId: Long,
        status: String,
        version: Int,
    ) = """{"igdb_game_id":$gameId,"status":"$status","removed":false,"version":$version,""" +
        """"added_at":"2026-12-29T10:00:00.000000Z","updated_at":"2026-12-29T10:00:00Z"}"""

    private fun MockRequestHandleScope.error(
        status: HttpStatusCode,
        code: String,
        retryAfter: String? = null,
    ): HttpResponseData {
        val headers = mutableListOf(HttpHeaders.ContentType to listOf("application/json"))
        retryAfter?.let { headers += HttpHeaders.RetryAfter to listOf(it) }
        return respond(
            """{"error":{"code":"$code","message":"m","request_id":"r"}}""",
            status,
            headersOf(*headers.toTypedArray()),
        )
    }

    private fun MockRequestHandleScope.imports(token: String): HttpResponseData {
        importsAnswer?.let { return error(it, "not_found") }
        val matching = if (canMatch) ""","match_ids_per_request":100,"match_titles_per_request":50""" else ""
        return respondJson(
            """{"now":"$now","open":$open,"limits":{"rows_per_request":100,"rows_per_day":10000,""" +
                """"imports_per_day":50$matching},"sources":{"steam":{"available":false,"connected":false}},""" +
                """"recent":[${recent(token)}]}""",
        )
    }

    /** The account's imports that changed something, newest first. */
    private fun recent(token: String): String =
        records.entries
            .filter { it.key.startsWith("$token ") && it.value.values.any { result -> result != "unchanged" } }
            .reversed()
            .joinToString(",") { (key, record) ->
                val counts = listOf("added", "moved", "updated").map { kind -> record.values.count { it == kind } }
                val started = key in takenBack
                val finished = started && given.getValue(key).keys.all { it in takenBack.getValue(key) }
                val until = undoUntil?.takeUnless { finished }?.let { "\"$it\"" }
                """{"id":"${key.substringAfter(' ')}","source":"picks","created_at":"$now",""" +
                    """"added":${counts[0]},"moved":${counts[1]},"updated":${counts[2]},""" +
                    """"undo_until":$until,"undo_started":${started && !finished}}"""
            }

    private suspend fun MockRequestHandleScope.undo(
        request: HttpRequestData,
        token: String,
    ): HttpResponseData {
        val key = "$token ${json(request).text("import_id")}"
        var undo = undos.removeFirstOrNull() ?: Undo.Answer
        while (undo is Undo.Hold) {
            undo.gate.await()
            undo = undo.then
        }
        if (undo is Undo.Refuse) return error(undo.status, undo.code, undo.retryAfter)
        val changes = given[key]
        if (changes.isNullOrEmpty() || undoUntil == null) return error(HttpStatusCode.Conflict, "undo_unavailable")
        val library = libraries.getValue(token)
        val outcomes = takenBack.getOrPut(key) { LinkedHashMap() }
        changes.keys.filterNot { it in outcomes }.take(undoPerCall).forEach { gameId ->
            val (before, after) = changes.getValue(gameId)
            val isUntouched = library[gameId] == after
            if (isUntouched) {
                if (before == null) library.remove(gameId) else library[gameId] = before
            }
            outcomes[gameId] = isUntouched
        }
        if (undo is Undo.TakeAndDrop) throw IOException("The answer was lost")
        val kept =
            outcomes.filterValues { !it }.keys.map { gameId ->
                val status = library[gameId]?.let { "\"$it\"" }
                """{"igdb_game_id":$gameId,"status":$status,"game":{"name":"Game $gameId","adult":false}}"""
            }
        val remaining = changes.size - outcomes.size
        return respondJson(
            """{"done":${remaining == 0},"undone":${outcomes.values.count { it }},"kept":${kept.size},""" +
                """"remaining":$remaining,"kept_games":[${kept.joinToString(",")}]}""",
        )
    }

    private suspend fun MockRequestHandleScope.match(
        request: HttpRequestData,
        token: String,
    ): HttpResponseData {
        val rows =
            json(request).getValue("rows").jsonArray.map { it.jsonObject }.map { row ->
                row["igdb_game_id"]?.jsonPrimitive?.long to row["title"]?.jsonPrimitive?.content
            }
        lookups += SentLookup(token, rows)
        var lookup = lookupQueue.removeFirstOrNull() ?: Lookup.Answer
        while (true) {
            lookup =
                when (lookup) {
                    is Lookup.Hold -> lookup.gate.await().let { lookup.then }
                    is Lookup.Slow -> delay(lookup.took).let { lookup.then }
                    else -> break
                }
        }
        return when (lookup) {
            is Lookup.Refuse -> error(lookup.status, lookup.code, lookup.retryAfter)
            Lookup.Drop -> throw IOException("The connection was lost")
            Lookup.NoneAvailable -> results(rows.map { found("unavailable") })
            else -> results(rows.map { (id, title) -> find(id, title) })
        }
    }

    private fun MockRequestHandleScope.results(results: List<String>) =
        respondJson("""{"results":[${results.joinToString(",")}]}""")

    private fun find(
        id: Long?,
        title: String?,
    ): String {
        if (id != null) return if (id in unknownIds) found("not_found") else found("matched", id)
        val words = checkNotNull(title).split(' ')
        val number = words.getOrNull(1)?.toLongOrNull()
        return when {
            number == null -> found("not_found")
            words[0].equals("Game", ignoreCase = true) -> found("matched", number)
            words[0] == "Twin" -> found("choose", number, number + 1000)
            words[0] == "Flaky" ->
                if (failedOnce.add(title)) found("unavailable") else found("matched", number)
            else -> found("not_found")
        }
    }

    private fun found(
        result: String,
        vararg ids: Long,
    ): String {
        val games = ids.joinToString(",") { """{"id":$it,"name":"Game $it"}""" }
        return """{"result":"$result","games":[$games]}"""
    }

    private suspend fun MockRequestHandleScope.save(
        request: HttpRequestData,
        token: String,
    ): HttpResponseData {
        val body = json(request)
        val rows = body.getValue("games").jsonArray.map { it.jsonObject }
        val id = body.text("import_id")
        sent +=
            SentBatch(
                token = token,
                importId = id,
                startedAt = body.text("started_at"),
                source = body.text("source"),
                mode = body.text("mode"),
                ids = rows.map { it.number("igdb_game_id") },
                statuses = rows.map { it.text("status") },
                fromWishlist = rows.filter { it["from_wishlist"] != null }.map { it.number("igdb_game_id") },
                rows = rows,
                bytes = (request.body as TextContent).text.encodeToByteArray().size,
            )
        if ("$token $id" in takenBack) return error(HttpStatusCode.Conflict, "import_undone")
        var batch = batches.removeFirstOrNull() ?: Batch.Save
        while (batch is Batch.Hold) {
            batch.gate.await()
            batch = batch.then
        }
        if (batch is Batch.Refuse) return error(batch.status, batch.code, batch.retryAfter)
        val answer = apply(token, id, rows, body.text("mode"))
        return when (batch) {
            Batch.SaveAndDrop -> throw IOException("The answer was lost")
            Batch.SaveAndGarble -> respondJson("{")
            is Batch.SaveAndAnswer -> respondJson(batch.change(answer))
            is Batch.SaveThenHold -> {
                batch.gate.await()
                respondJson(answer)
            }
            else -> respondJson(answer)
        }
    }

    private fun apply(
        token: String,
        importId: String,
        rows: List<JsonObject>,
        mode: String,
    ): String {
        val library = libraries.getOrPut(token) { mutableMapOf() }
        val record = records.getOrPut("$token $importId") { LinkedHashMap() }
        val results =
            rows.joinToString(",") { row ->
                val gameId = row.number("igdb_game_id")
                val result =
                    if (deferOnce.remove(gameId)) {
                        "deferred"
                    } else {
                        record.getOrPut(gameId) {
                            val held = library[gameId]
                            when {
                                held == null -> "added"
                                held == "wishlist" && row["from_wishlist"] != null -> "moved"
                                mode == "replace" -> "updated"
                                else -> "unchanged"
                            }.also {
                                if (it != "unchanged") {
                                    given.getOrPut("$token $importId") { LinkedHashMap() }[gameId] =
                                        held to row.text("status")
                                    library[gameId] = row.text("status")
                                }
                            }
                        }
                    }
                val status = library[gameId]?.let { "\"$it\"" }
                """{"igdb_game_id":$gameId,"result":"$result","status":$status}"""
            }
        val counts = listOf("added", "moved", "updated").map { kind -> record.values.count { it == kind } }
        return """{"import":{"id":"$importId","source":"picks","created_at":"$now","added":${counts[0]},""" +
            """"moved":${counts[1]},"updated":${counts[2]}},"results":[$results]}"""
    }

    private fun MockRequestHandleScope.standings(
        request: HttpRequestData,
        token: String,
    ): HttpResponseData {
        if (standingsFail || standingsLeft-- <= 0) return error(HttpStatusCode.ServiceUnavailable, "unavailable")
        val ids = json(request).getValue("ids").jsonArray.map { it.jsonPrimitive.long }
        val held =
            ids.mapNotNull { id -> libraries[token]?.get(id)?.let { """{"igdb_game_id":$id,"status":"$it"}""" } }
        return respondJson("""{"games":[${held.joinToString(",")}]}""")
    }

    /** The validator follows what the library holds, as the server's does. */
    private fun MockRequestHandleScope.overview(
        token: String,
        ifNoneMatch: String?,
    ): HttpResponseData {
        val validator = "\"s${libraries[token].orEmpty().toMap().hashCode()}\""
        val headers =
            headersOf(
                HttpHeaders.ETag to listOf(validator),
                HttpHeaders.ContentType to listOf("application/json"),
            )
        if (ifNoneMatch == validator) return respond("", HttpStatusCode.NotModified, headers)
        val statuses = libraries[token]?.values.orEmpty()
        val counts =
            listOf("playing", "completed", "backlog", "paused", "dropped")
                .joinToString(",") { status -> "\"$status\":${statuses.count { it == status }}" }
        val total = statuses.count { it != "wishlist" }
        return respond(
            """{"collection":{"total":$total,$counts},"wishlist":${statuses.size - total},"lists":[],""" +
                """"limits":{"games":5000,"lists":50,"games_per_list":500,"list_games_total":5000}}""",
            headers = headers,
        )
    }

    /** The whole collection on one page. */
    private fun MockRequestHandleScope.shelf(token: String): HttpResponseData {
        val items =
            libraries[token].orEmpty().filterValues { it != "wishlist" }.map { (id, status) ->
                """{"igdb_game_id":$id,"status":"$status","added_at":"2026-12-29T10:00:00.000000Z",""" +
                    """"version":1,"game":{"name":"Game $id","adult":false}}"""
            }
        return respondJson("""{"items":[${items.joinToString(",")}],"total":${items.size},"next_cursor":null}""")
    }

    private fun MockRequestHandleScope.cards(
        ids: IntRange,
        fails: Boolean,
    ): HttpResponseData {
        if (fails) return error(HttpStatusCode.InternalServerError, "oops")
        return respondJson(ids.joinToString(",", "[", "]") { """{"id":$it,"name":"Game $it"}""" })
    }

    /** The query `from 3 to 9` finds those games, a page at a time. */
    private fun MockRequestHandleScope.search(request: HttpRequestData): HttpResponseData {
        val words =
            request.url.parameters["q"]
                .orEmpty()
                .split(' ')
        val all = words[1].toInt()..words[3].toInt()
        val page = request.url.parameters["page"]?.toInt() ?: 1
        val size = request.url.parameters["pageSize"]?.toInt() ?: 20
        val first = all.first + (page - 1) * size
        return cards(first..minOf(all.last, first + size - 1), fails = false)
    }

    private fun json(request: HttpRequestData): JsonObject {
        check(request.method == HttpMethod.Post)
        return Json.parseToJsonElement((request.body as TextContent).text).jsonObject
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun JsonObject.number(key: String) = getValue(key).jsonPrimitive.long
}
