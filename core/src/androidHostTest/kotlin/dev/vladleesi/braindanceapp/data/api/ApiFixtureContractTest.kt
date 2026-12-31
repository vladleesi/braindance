// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api

import dev.vladleesi.braindanceapp.data.api.clients.BackendClient
import dev.vladleesi.braindanceapp.data.api.fixtures.API_FIXTURES_BASE_URL
import dev.vladleesi.braindanceapp.data.api.fixtures.createApiFixtureEngine
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every answer the offline fixtures give fits docs/openapi.json, and every error status they use is documented. */
class ApiFixtureContractTest {
    private val contract = Contract.load(File(System.getProperty("apiContractFile")))
    private val dispatcher = StandardTestDispatcher()
    private val client =
        BackendClient.build(
            debugHttpLogging = false,
            baseUrl = API_FIXTURES_BASE_URL,
            engine = createApiFixtureEngine(dispatcher),
        )
    private val problems = mutableListOf<String>()
    private val answered = mutableSetOf<String>()
    private var deliberatelyUnknownSeen = false

    @Test
    fun everyFixtureAnswerFitsTheContract() =
        runTest(dispatcher) {
            val gameIds = mutableSetOf<Int>()
            gameIds += pages { page -> listOf("page" to page) }.flatMap { get("v1/games/trending", it).ids() }
            gameIds +=
                pages("v1/games/all-time") { page -> listOf("page" to page) }
                    .flatMap { get("v1/games/all-time", it).ids() }
            gameIds += get("v1/games/all-time", listOf("page" to "2", "pageSize" to "50")).ids()
            gameIds += get("v1/games/top-of-year").jsonObject.getValue("games").ids()
            gameIds += get("v1/games/this-week").ids()
            gameIds +=
                pages { page -> listOf("page" to page, "pageSize" to "${HomeRepo.ANTICIPATED_PAGE_SIZE}") }
                    .flatMap { get("v1/games/anticipated", it).ids() }
            gameIds +=
                pages { page -> listOf("q" to "sample", "page" to page, "pageSize" to "${GameSearchRepo.PAGE_SIZE}") }
                    .flatMap { get("v1/games/search", it).ids() }
            for (event in get("v1/events").jsonArray) {
                gameIds += get("v1/events/games", listOf("id" to event.idText())).ids()
            }
            gameIds += LINK_ONLY_GAME_IDS
            openEveryGame(gameIds)
            for (giveaway in get("v1/giveaways").jsonArray) get("v1/giveaways/${giveaway.idText()}")
            get("v1/videos/latest")
            for (platform in listOf("playstation", "xbox", "switch", "pc")) {
                get("v1/games/popular", listOf("platform" to platform))
            }
            openEveryProfile()

            val gameAndGiveawayOperations =
                contract.operations.filter {
                    !it.path.startsWith("/v1/auth") &&
                        !it.path.startsWith("/v1/me")
                }
            assertEquals(
                gameAndGiveawayOperations.map { it.id }.toSortedSet(),
                answered.toSortedSet(),
                "operations answered",
            )
            assertEquals(emptyList(), problems, problems.joinToString("\n"))
            assertTrue(deliberatelyUnknownSeen, "the fixtures still show an unknown trending reason")
        }

    @Test
    fun everyErrorStatusIsDocumented() =
        runTest(dispatcher) {
            val requests =
                listOf(
                    "v1/games/details" to emptyList(),
                    "v1/games/details" to listOf("id" to "-1"),
                    "v1/games/recommendations" to listOf("id" to "$UNKNOWN_ID"),
                    "v1/games/recommendations" to listOf("id" to "x"),
                    "v1/games/search" to listOf("q" to "a", "page" to "1", "pageSize" to "20"),
                    "v1/games/search" to listOf("q" to "doom", "page" to "11", "pageSize" to "20"),
                    "v1/games/trending" to listOf("page" to "6"),
                    "v1/games/all-time" to listOf("page" to "6"),
                    "v1/games/all-time" to listOf("page" to "0"),
                    "v1/games/all-time" to listOf("pageSize" to "0"),
                    "v1/games/all-time" to listOf("pageSize" to "51"),
                    "v1/games/all-time" to listOf("page" to "3", "pageSize" to "50"),
                    "v1/games/top-of-year" to listOf("year" to "2025"),
                    "v1/games/this-week" to listOf("page" to "1"),
                    "v1/games/anticipated" to listOf("page" to "2", "pageSize" to "21"),
                    "v1/events/games" to listOf("id" to "0"),
                    "v1/profiles/nobody_here" to emptyList(),
                    "v1/profiles/pixel_moth/games" to listOf("status" to "wishlist"),
                    "v1/profiles/pixel_moth/games" to listOf("cursor" to "abc"),
                    "v1/profiles/pixel_moth/games" to listOf("limit" to "101"),
                    "v1/profiles/pixel_moth/wishlist" to listOf("sort" to "list"),
                    "v1/profiles/pixel_moth/lists/3f2a1c4e-8b7d-4e21-9a55-0c1d2e3f4a99" to emptyList(),
                    "v1/profiles/pixel_moth/lists/12345678" to emptyList(),
                    "v1/profiles/busy_bee" to emptyList(),
                    "v1/profiles/broken_lamp" to emptyList(),
                    "v1/videos/latest" to listOf("channel" to "other"),
                    "v1/games/popular" to emptyList(),
                    "v1/games/popular" to listOf("platform" to "amiga"),
                    "v1/giveaways/abc" to emptyList(),
                    "v1/giveaways/$UNKNOWN_ID" to emptyList(),
                )
            for ((path, query) in requests) {
                val response =
                    client.get(path) {
                        expectSuccess = false
                        query.forEach { (name, value) -> parameter(name, value) }
                    }
                val operation = contract.match("GET", "/$path")
                val status = response.status.value
                assertTrue(status >= HttpStatusCode.BadRequest.value, "$path $query answered $status")
                assertTrue(
                    operation?.response(status) != null,
                    "$path $query answered $status, not documented for ${operation?.id}",
                )
            }
        }

    /** Reads every tab of the sample profile page by page, with the page size the client sends. */
    private suspend fun openEveryProfile() {
        val limit = "${ProfileRepository.PAGE_SIZE}"
        val overview = get("v1/profiles/pixel_moth").jsonObject
        val listId =
            overview
                .getValue("lists")
                .jsonObject
                .getValue("items")
                .jsonArray
                .first()
                .idText()
        walk("v1/profiles/pixel_moth/games", listOf("sort" to "added", "limit" to limit))
        walk("v1/profiles/pixel_moth/games", listOf("status" to "playing", "sort" to "name", "limit" to limit))
        walk("v1/profiles/pixel_moth/wishlist", listOf("sort" to "release", "limit" to limit))
        walk("v1/profiles/pixel_moth/lists", listOf("limit" to limit))
        walk("v1/profiles/pixel_moth/lists/$listId", listOf("sort" to "list", "limit" to limit))
        // The first 8 characters open the same list, and its first page names them.
        val short = listId.take(SHORT_LIST_ID_LENGTH)
        walk("v1/profiles/pixel_moth/lists/$short", listOf("sort" to "list", "limit" to limit))
        val first = get("v1/profiles/pixel_moth/lists/$short", listOf("limit" to limit)).jsonObject
        val listJson = first.getValue("list").jsonObject
        if (listJson.getValue("id").jsonPrimitive.content != listId) problems += "$short opens another list"
        if (listJson.getValue("short_id").jsonPrimitive.content != short) problems += "$short is not its short_id"
        get("v1/profiles/quiet_owl")
    }

    /** Follows `next_cursor` until the last page. */
    private suspend fun walk(
        path: String,
        query: List<Pair<String, String>>,
    ) {
        var cursor: String? = null
        var pages = 0
        do {
            val body = get(path, query + listOfNotNull(cursor?.let { "cursor" to it })).jsonObject
            cursor = body.getValue("next_cursor").let { if (it is JsonNull) null else it.jsonPrimitive.content }
            pages++
        } while (cursor != null && pages <= MAX_PAGES)
    }

    /** Opens every game and what its page links to: recommendations, family members, and the canonical game. */
    private suspend fun openEveryGame(start: Set<Int>) {
        val pending = ArrayDeque(start)
        val opened = mutableSetOf<Int>()
        while (pending.isNotEmpty()) {
            val id = pending.removeFirst()
            if (!opened.add(id)) continue
            val details = get("v1/games/details", listOf("id" to "$id")).jsonArray
            if (details.isEmpty()) problems += "game $id is listed but has no details"
            val linked = mutableSetOf<Int>()
            details.map { it.jsonObject }.forEach { game ->
                game["canonical_id"]
                    ?.jsonPrimitive
                    ?.content
                    ?.toInt()
                    ?.let(linked::add)
                game["family"]?.jsonObject?.let { family ->
                    family["parent"]?.let { linked += it.idText().toInt() }
                    FAMILY_LISTS.forEach { list -> family[list]?.jsonArray?.forEach { linked += it.idText().toInt() } }
                }
            }
            linked += get("v1/games/recommendations", listOf("id" to "$id")).ids()
            pending += linked - opened
        }
    }

    /** Pages 1, 2, … of a feed until one comes back empty; [path] names the feed unless its parameters do. */
    private suspend fun pages(
        path: String? = null,
        query: (String) -> List<Pair<String, String>>,
    ): List<List<Pair<String, String>>> {
        val pages = mutableListOf<List<Pair<String, String>>>()
        var page = 1
        do {
            val request = query("$page")
            pages += request
            page++
        } while (get(path ?: pathOf(request), request, check = false).jsonArray.isNotEmpty() && page <= MAX_PAGES)
        return pages
    }

    private fun pathOf(query: List<Pair<String, String>>) =
        when {
            query.any { it.first == "q" } -> "v1/games/search"
            query.any { it.first == "pageSize" } -> "v1/games/anticipated"
            else -> "v1/games/trending"
        }

    /** A fixture answer, checked against its operation: the request as a client sends it, and the 200 body. */
    private suspend fun get(
        path: String,
        query: List<Pair<String, String>> = emptyList(),
        check: Boolean = true,
    ): JsonElement {
        val response =
            client.get(path) {
                expectSuccess = false
                query.forEach { (name, value) -> parameter(name, value) }
            }
        val body = Json.parseToJsonElement(response.bodyAsText())
        if (!check) return body
        val request = contract.checkRequest("GET", "/$path", query, null)
        val operation = request.operation ?: return body.also { problems += "GET /$path: no operation" }
        problems += request.violations.map { "GET /$path $query request: $it" }
        if (response.status != HttpStatusCode.OK) problems += "GET /$path $query answered ${response.status}"
        val violations = contract.checkResponse(operation, response.status.value, body)
        val (deliberate, broken) = violations.partition { it.isDeliberatelyUnknown(operation) }
        if (deliberate.isNotEmpty()) deliberatelyUnknownSeen = true
        problems += broken.map { "GET /$path $query: $it" }
        answered += operation.id
        return body
    }

    /**
     * The fixtures give one trending card a reason no API sends, so fixture builds show how a card treats a reason from
     * a newer API: without a label. That value is the only one allowed outside the contract's lists.
     */
    private fun ContractViolation.isDeliberatelyUnknown(operation: ContractOperation) =
        operation.id == "trendingNow" &&
            rule == EXTENSIBLE_ENUM &&
            pointer.matches(Regex("/[0-9]+/reason")) &&
            detail.startsWith("\"$DELIBERATELY_UNKNOWN_REASON\" ")

    private fun JsonElement.ids(): List<Int> = jsonArray.map { it.idText().toInt() }

    private fun JsonElement.idText(): String = (this as JsonObject).getValue("id").jsonPrimitive.content

    private companion object {
        const val UNKNOWN_ID = 999_999
        const val MAX_PAGES = 20
        const val SHORT_LIST_ID_LENGTH = 8
        const val DELIBERATELY_UNKNOWN_REASON = "anniversary"

        // The sample adult game, which no list shows: only a link opens it.
        val LINK_ONLY_GAME_IDS = setOf(901)
        val FAMILY_LISTS = listOf("variants", "extras", "other_versions", "included_in", "contents")
    }
}
