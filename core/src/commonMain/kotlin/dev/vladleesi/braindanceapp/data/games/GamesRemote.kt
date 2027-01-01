// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.games

import dev.vladleesi.braindanceapp.data.config.ApiConfig
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.toCoverUrl
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter

/** The API's games. What each answer says about the top of a game's page goes into [known]. */
class GamesRemote(
    private val backendHttpClient: HttpClient,
    val known: KnownGames = KnownGames(),
) {
    suspend fun events(): List<GamingEvent> = backendHttpClient.get(ApiConfig.Endpoints.EVENTS).body()

    suspend fun eventGames(id: Int): List<GameItem> =
        backendHttpClient
            .get(ApiConfig.Endpoints.EVENT_GAMES) {
                parameter("id", id)
            }.body<List<GameItem>>()
            .alsoKnown()

    suspend fun gameDetails(id: Int): List<GameItem> =
        backendHttpClient
            .get(ApiConfig.Endpoints.GAME_DETAILS) {
                parameter("id", id)
            }.body<List<GameItem>>()
            .onEach {
                it.relatives().forEach { game ->
                    remember(game.id, game.name, game.cover, game.hasBackdrop, game.status)
                }
            }.onEach(::rememberPage)

    /** The backend ranks recommendations; the default limit keeps one shared edge-cache URL per game. */
    suspend fun recommendations(id: Int): List<SimilarGame> =
        backendHttpClient
            .get(ApiConfig.Endpoints.GAME_RECOMMENDATIONS) {
                parameter("id", id)
            }.body<List<SimilarGame>>()
            .onEach { remember(it.id, it.name, it.cover, it.hasBackdrop, it.status) }

    /**
     * Page [page] (1-based) of [pageSize] Most Anticipated games. The first page leaves `page` out, so Home and the
     * full list share one edge-cache URL.
     */
    suspend fun mostAnticipated(
        pageSize: Int,
        page: Int = 1,
    ): List<GameItem> =
        backendHttpClient
            .get(ApiConfig.Endpoints.MOST_ANTICIPATED) {
                if (page > 1) parameter("page", page)
                parameter("pageSize", pageSize)
            }.body<List<GameItem>>()
            .alsoKnown()

    /**
     * One page of search results for a [query] in the API's canonical form, best match first. Every parameter is sent
     * explicitly, in a fixed order, so equal searches share one edge-cache URL.
     */
    suspend fun search(
        query: String,
        page: Int,
        pageSize: Int,
    ): List<GameItem> =
        backendHttpClient
            .get(ApiConfig.Endpoints.GAME_SEARCH) {
                parameter("q", query)
                parameter("page", page)
                parameter("pageSize", pageSize)
            }.body<List<GameItem>>()
            .alsoKnown()

    /**
     * Page [page] (1-based) of the ranked feed, at the API's default page size. The backend ranks and hydrates the
     * whole feed, so one request returns the finished cards. The first page sends no parameters, so Home and the full
     * list share one edge-cache URL.
     */
    suspend fun trendingNow(page: Int = 1): List<TrendingGameItem> =
        backendHttpClient
            .get(ApiConfig.Endpoints.TRENDING) {
                if (page > 1) parameter("page", page)
            }.body<List<TrendingGameItem>>()
            .onEach { remember(it.id, it.name, it.cover, it.hasBackdrop, it.status) }

    /**
     * Page [page] (1-based) of Popular of all time, at the API's default page size. The first page sends no
     * parameters, so Discover and the full list share one edge-cache URL.
     */
    suspend fun allTime(page: Int = 1): List<GameItem> =
        backendHttpClient
            .get(ApiConfig.Endpoints.ALL_TIME) {
                if (page > 1) parameter("page", page)
            }.body<List<GameItem>>()
            .alsoKnown()

    /** The best rated games of the current year with that year; the route takes no parameters. */
    suspend fun topOfYear(): TopGamesResponse =
        backendHttpClient
            .get(ApiConfig.Endpoints.TOP_OF_YEAR)
            .body<TopGamesResponse>()
            .also { it.games.alsoKnown() }

    /**
     * Games with a known first release day from yesterday to a week from today in UTC, most followed first. The
     * client picks its own local days from them.
     */
    suspend fun releasingThisWeek(): List<GameItem> =
        backendHttpClient.get(ApiConfig.Endpoints.THIS_WEEK).body<List<GameItem>>().alsoKnown()

    /** Up to 24 popular games of [platform]: `playstation`, `xbox`, `switch`, or `pc`. */
    suspend fun popularByPlatform(platform: String): List<GameItem> =
        backendHttpClient
            .get(ApiConfig.Endpoints.POPULAR) {
                parameter("platform", platform)
            }.body<List<GameItem>>()
            .alsoKnown()

    private fun List<GameItem>.alsoKnown(): List<GameItem> =
        onEach { remember(it.id, it.name, it.cover, it.hasBackdrop, it.status) }

    /**
     * The details know the picture and the status, so the page opens right the next time, whatever a card said. As on
     * the page, an edition without a cover has its game's.
     */
    private fun rememberPage(game: GameItem) =
        remember(
            game.id,
            game.name,
            game.cover?.takeIf { !it.url.isNullOrBlank() } ?: game.canonical?.cover,
            adult = game.adult || game.canonical?.adult == true,
            hasBackdrop = game.backdrop != null,
            status = game.status ?: game.canonical?.status,
        )

    private fun remember(
        id: Int?,
        name: String?,
        cover: Cover?,
        hasBackdrop: Boolean?,
        status: String?,
        adult: Boolean = false,
    ) {
        if (id == null || name == null) return
        val coverUrl = cover?.url?.takeIf(String::isNotBlank)?.toCoverUrl(CoverSize.P_720)
        known.remember(id.toLong(), name, coverUrl, adult, hasBackdrop, status)
    }
}

/** The other games that a game's details name, each with a page of its own. */
private fun GameItem.relatives(): List<FamilyGame> =
    with(family ?: canonical?.family ?: return emptyList()) {
        listOfNotNull(parent) + listOfNotNull(variants, extras, otherVersions, includedIn, contents).flatten()
    }
