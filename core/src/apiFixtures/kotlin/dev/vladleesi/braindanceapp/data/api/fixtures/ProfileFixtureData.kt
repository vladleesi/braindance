// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api.fixtures

import dev.vladleesi.braindanceapp.data.api.backendJson
import dev.vladleesi.braindanceapp.data.games.Cover
import dev.vladleesi.braindanceapp.data.library.GameRelease
import dev.vladleesi.braindanceapp.data.library.StatusCounts
import dev.vladleesi.braindanceapp.data.profile.PublicGame
import dev.vladleesi.braindanceapp.data.profile.PublicGamesPage
import dev.vladleesi.braindanceapp.data.profile.PublicList
import dev.vladleesi.braindanceapp.data.profile.PublicListCard
import dev.vladleesi.braindanceapp.data.profile.PublicListPage
import dev.vladleesi.braindanceapp.data.profile.PublicListsPage
import dev.vladleesi.braindanceapp.data.profile.PublicProfile
import io.ktor.http.Parameters
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Synthetic public profiles. Every name, handle, and text is invented. `pixel_moth` shows everything: sixty games, a
 * wishlist, and three lists. `quiet_owl` keeps its games and wishlist off and has no public list. `busy_bee` answers
 * 429 and `broken_lamp` 503, so a build can show those states. Every other handle is not available, which is also what
 * the API answers for a profile that is off, so a private profile cannot be told from one that does not exist.
 */
internal object ProfileFixtureData {
    const val RATE_LIMITED_HANDLE = "busy_bee"
    const val BUSY_HANDLE = "broken_lamp"
    const val RETRY_AFTER_SECONDS = "30"
    private const val HOST = "pixel_moth"
    private const val QUIET = "quiet_owl"
    private const val PAGE_DEFAULT = 50
    private const val PAGE_MAX = 100
    private const val FIRST_GAME_ID = 5001
    private const val GAME_COUNT = 60
    private const val WISHLIST_FIRST_ID = 6001
    private const val WISHLIST_COUNT = 14
    private const val RAIL_SIZE = 12
    private const val COVERS_PER_CARD = 4
    private const val SHORT_ID_LENGTH = 8

    // Each list starts differently, so each has a short ID. The first one's ID is the one the browser tests open.
    private const val COZY_LIST_ID = "3f2a1c4e-8b7d-4e21-9a55-0c1d2e3f4a51"
    private const val SHORT_LIST_ID = "7d1e9b30-8b7d-4e21-9a55-0c1d2e3f4a52"
    private const val BEATEN_LIST_ID = "b6a4c2f8-8b7d-4e21-9a55-0c1d2e3f4a53"
    private const val COZY_GAMES = 9
    private const val SHORT_GAMES = 6
    private const val BEATEN_GAMES = 12
    private const val RELEASE_MONTHS = 12
    private const val RELEASE_DAYS = 27
    private const val DAY_PRECISION = "day"
    private const val GAMES = "games"
    private const val LISTS = "lists"
    private const val SORT = "sort"
    private const val WISHLIST = "wishlist"
    private const val PLAYING = "playing"
    private const val COMPLETED = "completed"
    private const val NAME = "name"
    private const val RELEASE = "release"
    private const val LIST = "list"
    private const val LIST_PATH_SEGMENTS = 3

    // The API writes a missing text as null, never leaves it out: next_cursor, description, and bio are required.
    private val profileJson = Json(backendJson) { explicitNulls = true }
    private val statuses = listOf(PLAYING, COMPLETED, COMPLETED, "backlog", "paused", "dropped")
    private val sorts = setOf("added", NAME, RELEASE)
    private val listSorts = setOf(LIST, NAME, RELEASE)

    private val games: List<PublicGame> by lazy {
        // Newest added first, the order the API calls "added".
        (GAME_COUNT downTo 1).map { number ->
            game(FIRST_GAME_ID + number - 1, "Profile Game $number", statuses[number % statuses.size])
        }
    }
    private val wishlist: List<PublicGame> by lazy {
        (WISHLIST_COUNT downTo 1).map { number -> game(WISHLIST_FIRST_ID + number - 1, "Wished Game $number", null) }
    }
    private val lists: List<PublicList> =
        listOf(
            PublicList(COZY_LIST_ID, "Cozy weekends", "Slow games for rainy days.", COZY_GAMES, "2026-12-12"),
            PublicList(SHORT_LIST_ID, "Short and sweet", null, SHORT_GAMES, "2026-11-30"),
            PublicList(
                BEATEN_LIST_ID,
                "Beaten in 2026",
                "Everything finished this year.",
                BEATEN_GAMES,
                "2026-10-04",
            ),
        )

    private fun game(
        id: Int,
        name: String,
        status: String?,
    ) = PublicGame(
        igdbGameId = id.toLong(),
        name = name,
        status = status,
        cover = Cover(id = id, url = "//$API_FIXTURES_HOST/igdb/image/upload/t_thumb/cover-$id.jpg"),
        release = GameRelease(date = releaseOf(id), precision = DAY_PRECISION),
    )

    // A fixed date per game, so sorting by release has an order.
    private fun releaseOf(id: Int): String {
        val month = ((id % RELEASE_MONTHS) + 1).toString().padStart(2, '0')
        val day = ((id % RELEASE_DAYS) + 1).toString().padStart(2, '0')
        return "2025-$month-$day"
    }

    private fun counts(): StatusCounts {
        val byStatus = games.groupingBy { it.status }.eachCount()
        return StatusCounts(
            total = games.size,
            playing = byStatus[PLAYING] ?: 0,
            completed = byStatus[COMPLETED] ?: 0,
            backlog = byStatus["backlog"] ?: 0,
            paused = byStatus["paused"] ?: 0,
            dropped = byStatus["dropped"] ?: 0,
        )
    }

    private fun overview(): PublicProfile =
        PublicProfile(
            handle = "Pixel_Moth",
            displayName = "Pixel Moth",
            bio = "Action games, long RPGs, and anything with a good parry.",
            joined = "2026-03",
            games =
                PublicProfile.Games(
                    counts = counts(),
                    playing = games.filter { it.status == PLAYING }.take(RAIL_SIZE).map { it.copy(status = null) },
                    completed =
                        games
                            .filter { it.status == COMPLETED }
                            .take(
                                RAIL_SIZE,
                            ).map { it.copy(status = null) },
                ),
            wishlist = PublicProfile.Wishlist(wishlist.size, wishlist.take(RAIL_SIZE)),
            lists = PublicProfile.Lists(lists.size, lists.map(::card)),
        )

    private fun quiet(): PublicProfile =
        PublicProfile(
            handle = "Quiet_Owl",
            displayName = null,
            bio = null,
            joined = "2026-12",
            lists = PublicProfile.Lists(0, emptyList()),
        )

    private fun card(list: PublicList) =
        PublicListCard(
            list.id,
            list.name,
            list.description,
            list.gameCount,
            list.updatedOn,
            games.take(COVERS_PER_CARD).mapNotNull { it.cover },
        )

    /**
     * The JSON for the profile path [path] (after `v1/profiles/`), or null when the API answers 404 for it. A path or
     * query the API refuses is a [Refused].
     */
    fun answer(
        path: String,
        parameters: Parameters,
    ): Answer {
        val parts = path.split('/')
        val handle = parts.first().lowercase()
        return when {
            handle == RATE_LIMITED_HANDLE -> Answer.RateLimited
            handle == BUSY_HANDLE -> Answer.Busy
            handle != HOST && handle != QUIET -> Answer.NotFound
            parts.size == 1 -> Answer.Json(profileJson.encodeToString(if (handle == HOST) overview() else quiet()))
            handle == QUIET && parts[1] != LISTS -> Answer.NotFound
            handle == QUIET -> pageOfLists(emptyList(), parameters)
            parts.size == 2 && parts[1] == GAMES -> pageOfGames(games, parameters, withStatus = true)
            parts.size == 2 && parts[1] == WISHLIST -> pageOfGames(wishlist, parameters, withStatus = false)
            parts.size == 2 && parts[1] == LISTS -> pageOfLists(lists, parameters)
            parts.size == LIST_PATH_SEGMENTS && parts[1] == LISTS -> pageOfList(parts[2], parameters)
            else -> Answer.NotFound
        }
    }

    sealed interface Answer {
        data class Json(
            val body: String,
        ) : Answer

        data object NotFound : Answer

        data object BadRequest : Answer

        data object RateLimited : Answer

        data object Busy : Answer
    }

    private fun pageOfGames(
        source: List<PublicGame>,
        parameters: Parameters,
        withStatus: Boolean,
    ): Answer {
        val page = pageOrNull(parameters, sorts) ?: return Answer.BadRequest
        val status = parameters["status"]
        if (status != null && (!withStatus || status !in statuses)) return Answer.BadRequest
        val wanted = source.filter { status == null || it.status == status }
        val sorted = sort(wanted, page.sort ?: if (withStatus) "added" else "release")
        val items = sorted.drop(page.offset).take(page.limit)
        val next = (page.offset + page.limit).takeIf { it < sorted.size }
        val shown = if (withStatus) items else items.map { it.copy(status = null) }
        return Answer.Json(
            profileJson.encodeToString(PublicGamesPage(shown, sorted.size.toLong(), next?.let(::cursor))),
        )
    }

    private fun pageOfLists(
        source: List<PublicList>,
        parameters: Parameters,
    ): Answer {
        val page = pageOrNull(parameters, emptySet()) ?: return Answer.BadRequest
        val items = source.drop(page.offset).take(page.limit)
        val next = (page.offset + page.limit).takeIf { it < source.size }
        return Answer.Json(
            profileJson.encodeToString(PublicListsPage(items.map(::card), source.size.toLong(), next?.let(::cursor))),
        )
    }

    private fun pageOfList(
        id: String,
        parameters: Parameters,
    ): Answer {
        // The whole ID, or its first 8 characters while one list starts with them, as the API opens a list.
        val matching = lists.filter { if (id.length == SHORT_ID_LENGTH) it.id.startsWith(id) else it.id == id }
        val list = matching.singleOrNull() ?: return Answer.NotFound
        val page = pageOrNull(parameters, listSorts) ?: return Answer.BadRequest
        val members = games.takeLast(list.gameCount).reversed().map { it.copy(status = null) }
        val sorted = sort(members, page.sort ?: LIST)
        val items = sorted.drop(page.offset).take(page.limit)
        val next = (page.offset + page.limit).takeIf { it < sorted.size }
        return Answer.Json(
            profileJson.encodeToString(
                PublicListPage(
                    list.copy(shortId = list.id.take(SHORT_ID_LENGTH)).takeIf { page.offset == 0 },
                    items,
                    sorted.size.toLong(),
                    next?.let(::cursor),
                ),
            ),
        )
    }

    private fun sort(
        source: List<PublicGame>,
        sort: String,
    ): List<PublicGame> =
        when (sort) {
            NAME -> source.sortedBy { it.name.lowercase() }
            RELEASE -> source.sortedWith(compareBy({ it.release?.date }, { it.igdbGameId }))
            LIST -> source.reversed()
            else -> source
        }

    private class Page(
        val sort: String?,
        val offset: Int,
        val limit: Int,
    )

    // A cursor is "c" and the offset, which is enough to page the sample data. The API's are opaque.
    private fun cursor(offset: Int) = "c$offset"

    private fun pageOrNull(
        parameters: Parameters,
        allowedSorts: Set<String>,
    ): Page? {
        val sort = parameters[SORT]
        if (sort != null && sort !in allowedSorts) return null
        val limit = parameters["limit"]?.toIntOrNull() ?: PAGE_DEFAULT
        if (limit !in 1..PAGE_MAX) return null
        val cursor = parameters["cursor"]
        val offset =
            if (cursor ==
                null
            ) {
                0
            } else {
                cursor.removePrefix("c").toIntOrNull()?.takeIf { cursor.startsWith("c") } ?: return null
            }
        return Page(sort, offset, limit)
    }
}
