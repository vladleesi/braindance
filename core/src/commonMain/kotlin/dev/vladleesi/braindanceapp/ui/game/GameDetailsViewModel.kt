// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.Outcome
import dev.vladleesi.braindanceapp.data.games.GameDetailsRepo
import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.data.games.GameRating
import dev.vladleesi.braindanceapp.data.games.KnownGame
import dev.vladleesi.braindanceapp.data.games.NamedItem
import dev.vladleesi.braindanceapp.data.games.Platform
import dev.vladleesi.braindanceapp.data.games.SimilarGame
import dev.vladleesi.braindanceapp.data.games.TimeToBeat
import dev.vladleesi.braindanceapp.data.games.WebsiteType
import dev.vladleesi.braindanceapp.data.games.Websites
import dev.vladleesi.braindanceapp.data.library.ReleasePrecision
import dev.vladleesi.braindanceapp.data.library.label
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.ScreenViewModel
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.ParentPlatformType
import dev.vladleesi.braindanceapp.utils.StoreTypeModel
import dev.vladleesi.braindanceapp.utils.formatDate
import dev.vladleesi.braindanceapp.utils.orZero
import dev.vladleesi.braindanceapp.utils.parentPlatformTypes
import dev.vladleesi.braindanceapp.utils.toCoverUrl
import dev.vladleesi.braindanceapp.utils.toSafeExternalUrl
import dev.vladleesi.braindanceapp.utils.toStoreTypes
import dev.vladleesi.braindanceapp.utils.utcDateOrNull
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import dev.vladleesi.braindanceapp.data.library.ReleaseDate as DatedRelease

class GameDetailsViewModel(
    private val gameId: Int,
    private val gameDetailsRepo: GameDetailsRepo,
) : ScreenViewModel() {
    private val detailsState = MutableStateFlow<GameDetailsState>(GameDetailsState.Loading(preview(gameId)))
    val gameDetailsState: StateFlow<GameDetailsState> = detailsState.asStateFlow()

    private val _recommendations = MutableStateFlow<RecommendationsState>(RecommendationsState.Loading)

    /** Loaded independently so a slow or failed recommendation request never delays or replaces the details. */
    val recommendations: StateFlow<RecommendationsState> = _recommendations.asStateFlow()

    // One running load each: a refresh cancels the previous loads, so an older response can never replace a newer one.
    private var detailsJob: Job? = null
    private var recommendationsJob: Job? = null

    // The entry or version the page shows: the screen's game at first, then each version switched to in place.
    private val shownIdState = MutableStateFlow(gameId.toLong())
    private var shownId: Int
        get() = shownIdState.value.toInt()
        set(value) {
            shownIdState.value = value.toLong()
        }

    /**
     * The release the page shows now, as the library knows it: the page's own game or the version switched to, at
     * once when a switch starts. It is the page's, not the details', because an edition's details carry its game's id.
     */
    val shownGameId: StateFlow<Long> = shownIdState.asStateFlow()

    // The details this page has loaded, by the ID they were requested for, so switching back to a version shows it at
    // once with no request. It holds only the versions the selector offers, so it never outgrows the selector, and a
    // refresh starts over.
    private val loadedDetails = mutableMapOf<Int, GameDetails>()

    // The game similar games were last requested for, so switching versions of one game requests them once.
    private var recommendationsFor: Int? = null

    override fun onLoad() {
        loadDetails(shownId, inPlace = false)
    }

    override fun onRefresh() {
        loadedDetails.clear()
        loadDetails(shownId, inPlace = false)
    }

    /** Keeps [details] for a later switch back to [id], with only the loaded versions its selector still offers. */
    private fun keepLoaded(
        id: Int,
        details: GameDetails,
    ) {
        val offered =
            details.relations.versions
                ?.options
                .orEmpty()
                .mapTo(mutableSetOf()) { it.id }
        loadedDetails.keys.retainAll(offered)
        if (id in offered) loadedDetails[id] = details
    }

    /** Whether [id] has loaded on this page, so [showVersion] would show it at once. */
    fun hasLoaded(id: Int): Boolean = id in loadedDetails

    /**
     * Shows [id], the page's game or one of its versions, in place, as the version selector switches them. A
     * version this page has loaded shows at once, with no request and no loading state. Otherwise the page stays on
     * screen, with [id] selected at once, until its details replace it. Before the page has loaded, or after it
     * failed, [id] loads as a page of its own.
     */
    fun showVersion(id: Int) {
        if (id == shownId) return
        shownId = id
        loadedDetails[id]?.let { details ->
            detailsJob?.cancel()
            detailsState.value = GameDetailsState.Success(details)
            if (details.id != recommendationsFor) loadRecommendations(details.id)
            return
        }
        val shown = (detailsState.value as? GameDetailsState.Success)?.gameDetails
        if (shown == null) {
            loadDetails(id, inPlace = false)
            return
        }
        detailsState.value = GameDetailsState.Success(shown.selecting(id), isSwitchingVersion = true)
        loadDetails(id, inPlace = true)
    }

    private fun loadDetails(
        id: Int,
        inPlace: Boolean,
    ) {
        detailsJob?.cancel()
        detailsJob =
            viewModelScope.launch {
                if (!inPlace) {
                    detailsState.value = GameDetailsState.Loading(preview(id))
                    loadRecommendations(id)
                }
                detailsState.value =
                    when (val outcome = gameDetailsRepo.gameDetails(id)) {
                        is Outcome.Success -> {
                            val details = outcome.value.toGameDetails()
                            keepLoaded(id, details)
                            // An edition or update shows its game's relations, so similar games follow the game.
                            if (details.id != recommendationsFor) loadRecommendations(details.id)
                            GameDetailsState.Success(details)
                        }

                        is Outcome.Failure ->
                            if (outcome.error == DataError.NotFound) {
                                GameDetailsState.NotFound
                            } else {
                                BLogger.error(message = "Game details unavailable", throwable = outcome.cause)
                                GameDetailsState.Error(outcome.error, preview(id))
                            }
                    }
            }
    }

    private fun preview(id: Int): GameDetails? = gameDetailsRepo.knownGame(id)?.toPreview(id)

    private fun loadRecommendations(gameId: Int) {
        recommendationsFor = gameId
        recommendationsJob?.cancel()
        _recommendations.value = RecommendationsState.Loading
        recommendationsJob =
            viewModelScope.launch {
                _recommendations.value =
                    when (val outcome = gameDetailsRepo.recommendations(gameId)) {
                        is Outcome.Success -> RecommendationsState.Success(outcome.value.toCards())
                        is Outcome.Failure -> {
                            // The section is optional: keep the details visible and leave it hidden until a refresh.
                            BLogger.error(message = "Recommendations unavailable", throwable = outcome.cause)
                            RecommendationsState.Unavailable
                        }
                    }
            }
    }
}

/** What the page can draw of a game before its details arrive: its name, cover and status. */
private fun KnownGame.toPreview(id: Int) =
    GameDetails(
        id = id,
        name = name,
        summary = "",
        storyline = "",
        coverImageUrl = coverUrl.orEmpty(),
        backdrop = null,
        // Most games have a picture, so one that is not known to have none is expected to.
        expectsBackdrop = hasBackdrop != false && !adult,
        isAdult = adult,
        badges = listOfNotNull(GameBadge.Adult.takeIf { adult }, statusBadge(status)),
        releaseDate = null,
        platforms = emptyList(),
        stores = emptyList(),
        genres = emptyList(),
    )

/**
 * The page for this details response. An edition or update with a known canonical game is shown as that release of
 * its game: its own name, cover, release date, platforms, genres, stores, summary, screenshot, and media, with the
 * game's for anything IGDB lacks for it, and the game's versions and related releases with it selected. The page
 * keeps the game's ID, so relations and similar games follow the game. Without a canonical game, the entry is shown
 * as a game of its own.
 */
private fun GameItem.toGameDetails(): GameDetails {
    val game = canonical?.takeIf { canonicalId != null && canonicalId != id } ?: this
    val selected = if (game === this) null else toSelectedVariant()
    val shown = if (selected == null) game else withFallbackTo(game)
    // Like store links, media falls back as a whole: a release without any shows its game's videos and screenshots.
    val ownMedia = mediaGallery(videos, screenshots)
    return shown.toPageDetails(
        game = game,
        selectedVariant = selected,
        relations = gameRelations(game, selected),
        media = if (ownMedia.isEmpty && game !== this) mediaGallery(game.videos, game.screenshots) else ownMedia,
        // The API sends no images or text for an adult game, so the page only tags it and explains why.
        adult = adult || game.adult,
    )
}

/**
 * The first release date, written as exactly as the API knows it: "Feb 24, 2017", "Feb 2017", "Q1 2017" or "2017".
 * [GameItem.releaseDates] holds one date for each platform and region, in no order, and may hold early access too, so
 * [GameItem.firstReleaseDate] decides which of them it is. Null without any date.
 */
private fun GameItem.releaseDateLabel(): String? {
    val written = releaseDates.orEmpty().mapNotNull { it.human?.takeIf(String::isNotBlank) }
    val firstDay = firstReleaseDate?.utcDateOrNull()
    val fromExactToRough =
        listOfNotNull(firstReleaseDate?.formatDate()) +
            listOf(ReleasePrecision.Month, ReleasePrecision.Quarter, ReleasePrecision.Year)
                .mapNotNull { precision -> firstDay?.let { DatedRelease(it, precision).label() } }
    return fromExactToRough.firstOrNull(written::contains) ?: written.firstOrNull() ?: firstReleaseDate?.formatDate()
}

/** This release's own data, field by field, with [game]'s where this release has none. */
private fun GameItem.withFallbackTo(game: GameItem): GameItem {
    val hasDate = !releaseDates.isNullOrEmpty() || firstReleaseDate != null
    return copy(
        name = name?.takeIf(String::isNotBlank) ?: game.name,
        cover = cover?.takeIf { !it.url.isNullOrBlank() } ?: game.cover,
        firstReleaseDate = if (hasDate) firstReleaseDate else game.firstReleaseDate,
        releaseDates = if (hasDate) releaseDates else game.releaseDates,
        genres = genres?.takeIf { it.isNotEmpty() } ?: game.genres,
        platforms = platforms?.takeIf { it.isNotEmpty() } ?: game.platforms,
        summary = summary?.takeIf(String::isNotBlank) ?: game.summary,
        developers = developers?.takeIf { it.isNotEmpty() } ?: game.developers,
        publishers = publishers?.takeIf { it.isNotEmpty() } ?: game.publishers,
        gameModes = gameModes?.takeIf { it.isNotEmpty() } ?: game.gameModes,
        playerPerspectives = playerPerspectives?.takeIf { it.isNotEmpty() } ?: game.playerPerspectives,
        themes = themes?.takeIf { it.isNotEmpty() } ?: game.themes,
        series = series?.takeIf { it.isNotEmpty() } ?: game.series,
        criticRating = criticRating ?: game.criticRating,
        userRating = userRating ?: game.userRating,
        timeToBeat = timeToBeat ?: game.timeToBeat,
        status = status ?: game.status,
        storyline = storyline?.takeIf(String::isNotBlank) ?: game.storyline,
    )
}

/** A kind of game website the page links to; the shared module's `label` names it. */
enum class GameWebsiteType(
    val apiType: WebsiteType,
    val isSocial: Boolean = false,
) {
    Official(WebsiteType.OFFICIAL),
    FanWiki(WebsiteType.WIKIA),
    Wikipedia(WebsiteType.WIKIPEDIA),
    Facebook(WebsiteType.FACEBOOK, isSocial = true),
    X(WebsiteType.TWITTER, isSocial = true),
    Twitch(WebsiteType.TWITCH, isSocial = true),
    Instagram(WebsiteType.INSTAGRAM, isSocial = true),
    YouTube(WebsiteType.YOUTUBE, isSocial = true),
    Reddit(WebsiteType.REDDIT, isSocial = true),
    Discord(WebsiteType.DISCORD, isSocial = true),
    Bluesky(WebsiteType.BLUESKY, isSocial = true),
}

private val gameWebsiteTypes = GameWebsiteType.entries.associateBy(GameWebsiteType::apiType)

private fun List<Websites>?.toWebsiteLinks(): List<GameWebsite> =
    orEmpty().mapNotNull { website ->
        val type = gameWebsiteTypes[website.type] ?: return@mapNotNull null
        val url = website.url.toSafeExternalUrl() ?: return@mapNotNull null
        GameWebsite(type, url)
    }

/** A release's links take precedence for each website type, with the game's links filling in the rest. */
private fun GameItem.websiteLinks(game: GameItem): GameWebsiteLinks {
    val own = websites.toWebsiteLinks()
    val links =
        if (game === this) {
            own
        } else {
            own + game.websites.toWebsiteLinks().filterNot { shared -> own.any { it.type == shared.type } }
        }
    val (websites, socials) =
        links
            .sortedBy { it.type != GameWebsiteType.Official }
            .distinctBy(GameWebsite::url)
            .partition { !it.type.isSocial }
    return GameWebsiteLinks(websites, socials)
}

/** This page with [id] selected among its versions, while that version's details load. */
private fun GameDetails.selecting(id: Int): GameDetails =
    copy(relations = relations.copy(versions = relations.versions?.copy(selectedId = id)))

private fun GameItem.toSelectedVariant(): SelectedVariant? {
    val id = id ?: return null
    return SelectedVariant(
        id = id,
        name = name.orEmpty(),
        kind = kind ?: GameKind.OTHER,
    )
}

private fun GameItem.toPageDetails(
    game: GameItem,
    selectedVariant: SelectedVariant?,
    relations: GameRelations,
    media: MediaGallery,
    adult: Boolean,
) = GameDetails(
    id = game.id.orZero(),
    isAdult = adult,
    name = name.orEmpty(),
    summary = summary.orEmpty(),
    storyline =
        storyline
            .orEmpty()
            .trim()
            .takeUnless { it == summary.orEmpty().trim() }
            .orEmpty(),
    facts = toFacts(),
    playTimes = timeToBeat?.toPlayTimes(),
    badges = listOfNotNull(GameBadge.Adult.takeIf { adult }) + toBadges(),
    overview =
        overviewHighlights(
            modes = gameModes.names(),
            themes = themes.names(),
            perspectives = playerPerspectives.names(),
            genres = genres.orEmpty().mapNotNull { it.name },
            mainStorySeconds = timeToBeat?.hastily,
        ),
    themes = themes.names(),
    // The same size and URL the cards request: the file is usually already in the disk cache (the browser's HTTP
    // cache on Web) from the card that opened the screen, and the original (about 9x the bytes) is never
    // downloaded or decoded.
    coverImageUrl =
        cover
            ?.url
            ?.toCoverUrl(CoverSize.P_720)
            .orEmpty(),
    backdrop = backdrop?.url?.takeIf(String::isNotBlank)?.toBackdropImage(),
    releaseDate = releaseDateLabel(),
    platforms = platforms.orEmpty().parentPlatformTypes(),
    releasePlatforms = platforms.orEmpty(),
    platformNames = platforms.orEmpty().mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }.distinct(),
    developer = developers.names().takeIf { it.isNotEmpty() }?.joinToString(", "),
    // A release no store sells, such as a boxed edition or a free update, is obtained through its game.
    stores =
        websites
            .orEmpty()
            .toStoreTypes()
            .ifEmpty { if (game === this) emptyList() else game.websites.orEmpty().toStoreTypes() },
    websiteLinks = if (adult) GameWebsiteLinks() else websiteLinks(game),
    genres =
        genres.orEmpty().map { genre ->
            GenreTag(
                id = genre.id.orZero(),
                name = genre.name.orEmpty(),
            )
        },
    selectedVariant = selectedVariant,
    isEditionOrUpdate = kind == GameKind.EDITION || kind == GameKind.UPDATE,
    relations = relations,
    media = media,
)

private fun GameItem.toFacts(): GameFactsModel =
    GameFactsModel(
        rows =
            listOfNotNull(
                developers.fact(FactLabel.Developer),
                publishers.fact(FactLabel.Publisher),
                series.fact(FactLabel.Series),
                gameModes.fact(FactLabel.Modes),
                playerPerspectives.fact(FactLabel.Perspective),
            ),
    )

private fun List<NamedItem>?.names() = orEmpty().map { it.name.trim() }.filter(String::isNotEmpty).distinct()

private fun List<NamedItem>?.fact(label: FactLabel) =
    names().takeIf { it.isNotEmpty() }?.let { GameFact(label, it.joinToString(", ")) }

private fun TimeToBeat.toPlayTimes(): GamePlayTimes? {
    val longest = maxOf(hastily ?: 0, normally ?: 0, completely ?: 0)
    if (longest <= 0) return null

    fun estimate(
        label: PlayTimeLabel,
        seconds: Long?,
    ): PlayTime? {
        if (seconds == null) return null
        val hours = roundedPlayHours(seconds) ?: return null
        return PlayTime(label, hours, (seconds.toDouble() / longest).toFloat())
    }

    return GamePlayTimes(
        estimates =
            listOfNotNull(
                estimate(PlayTimeLabel.Main, hastily),
                estimate(PlayTimeLabel.Extra, normally),
                estimate(PlayTimeLabel.Complete, completely),
            ),
        sampleCount = count.takeIf { it > 0 },
    )
}

private fun GameItem.toBadges() =
    listOfNotNull(
        criticRating.badge(ScoreLabel.Critic),
        userRating.badge(ScoreLabel.User),
        statusBadge(status),
    )

private fun statusBadge(apiName: String?): GameBadge.Status? =
    GameBadge.Status.entries.firstOrNull { it.apiName == apiName }

private fun GameRating?.badge(label: ScoreLabel): GameBadge? =
    this?.takeIf { it.score in 0..MAX_RATING }?.let { GameBadge.Score(label, it.score) }

private const val MAX_RATING = 100

data class GameFactsModel(
    val rows: List<GameFact> = emptyList(),
) {
    val isEmpty: Boolean get() = rows.isEmpty()
}

data class GameFact(
    val labelKey: FactLabel,
    val value: String,
)

/** Which fact a [GameFact] row states; the shared module's `label` names it. */
enum class FactLabel {
    Developer,
    Publisher,
    Series,
    Modes,
    Perspective,
}

data class GamePlayTimes(
    val estimates: List<PlayTime>,
    val sampleCount: Int? = null,
)

data class PlayTime(
    val labelKey: PlayTimeLabel,
    val hours: Long,
    /** The share of the longest available estimate, calculated before rounding the displayed hours. */
    val relativeLength: Float,
)

/** Which estimate a [PlayTime] is; the shared module's `label` names it. */
enum class PlayTimeLabel {
    Main,
    Extra,
    Complete,
}

/** Whose rating a [GameBadge.Score] shows; the shared module's `label` names it. */
enum class ScoreLabel {
    Critic,
    User,
}

sealed interface GameBadge {
    /** An adult game: the API sends no images or description for it. */
    data object Adult : GameBadge

    data class Score(
        val labelKey: ScoreLabel,
        val score: Int,
    ) : GameBadge

    /** A development or store status; the shared module's `label` names it. */
    enum class Status(
        val apiName: String,
    ) : GameBadge {
        Alpha("alpha"),
        Beta("beta"),
        EarlyAccess("early_access"),
        Offline("offline"),
        Cancelled("cancelled"),
        Rumored("rumored"),
        Delisted("delisted"),
    }
}

/**
 * The API's backdrop as a ladder of IGDB's sizes up to 1080p, from which a layout takes the one its picture needs.
 */
private fun String.toBackdropImage() =
    BackdropImage(
        compactUrl = toCoverUrl(CoverSize.SCREENSHOT_MED),
        wideUrl = toCoverUrl(CoverSize.SCREENSHOT_BIG),
        hdUrl = toCoverUrl(CoverSize.P_720),
        fullHdUrl = toCoverUrl(CoverSize.P_1080),
    )

// Cards without an ID cannot be opened, and lazy lists need unique keys.
private fun List<SimilarGame>.toCards() =
    mapNotNull { game ->
        val id = game.id ?: return@mapNotNull null
        GameCardModel(
            id = id,
            title = game.name.orEmpty(),
            backgroundImageUrl =
                game.cover
                    ?.url
                    ?.toCoverUrl(CoverSize.P_720)
                    .orEmpty(),
        )
    }.distinctBy { it.id }

sealed interface RecommendationsState {
    data object Loading : RecommendationsState

    data class Success(
        val games: List<GameCardModel>,
    ) : RecommendationsState

    /** The request failed; the optional section stays hidden until a refresh. */
    data object Unavailable : RecommendationsState
}

sealed class GameDetailsState {
    /**
     * The details are on their way. [preview] holds the game's name and cover, and nothing else, when a list or another
     * page has shown them, so the page can draw its head at once. It is null when nothing is known, as after a reload.
     */
    data class Loading(
        val preview: GameDetails? = null,
    ) : GameDetailsState()

    /** The backend has no game with this ID. */
    data object NotFound : GameDetailsState()

    data class Success(
        val gameDetails: GameDetails,
        /** Another version is loading in place; the release's own details are about to change. */
        val isSwitchingVersion: Boolean = false,
    ) : GameDetailsState()

    /** [preview] is the one the page showed while it loaded. */
    data class Error(
        val error: DataError,
        val preview: GameDetails? = null,
    ) : GameDetailsState()
}

data class GameDetails(
    /** The game's ID; on an edition's or update's page, the ID of its game, whose relations the page shows. */
    val id: Int,
    /** The shown release's name: the selected edition's or update's on its page. */
    val name: String,
    val summary: String,
    val storyline: String,
    val coverImageUrl: String,
    /** The hero's background, or null when the game has no still screenshot. */
    val backdrop: BackdropImage?,
    /** Before the details arrive: whether a [backdrop] is likely to come, so the hero keeps its place. */
    val expectsBackdrop: Boolean = false,
    val releaseDate: String?,
    val platforms: List<ParentPlatformType>,
    /** The platforms' own names, such as "PlayStation 5", for the hero's facts; empty when the API has none. */
    val platformNames: List<String> = emptyList(),
    /** The shown release's platforms with their ids, which the game's log offers. */
    val releasePlatforms: List<Platform> = emptyList(),
    /** The developers, joined; null when the API names none, which hides the fact. */
    val developer: String? = null,
    val stores: List<StoreTypeModel>,
    val genres: List<GenreTag>,
    /** The edition or update the page was opened for, or null on the game's own page. */
    val selectedVariant: SelectedVariant? = null,
    /** The shown release is an edition or an update, also when the API sent no game it belongs to. */
    val isEditionOrUpdate: Boolean = false,
    /** The game it belongs to, its versions, and its related releases. */
    val relations: GameRelations = GameRelations(),
    /** The shown release's videos and screenshots; empty when it has none, which hides the section. */
    val media: MediaGallery = MediaGallery(),
    val facts: GameFactsModel = GameFactsModel(),
    val playTimes: GamePlayTimes? = null,
    val badges: List<GameBadge> = emptyList(),
    val overview: List<OverviewHighlight> = emptyList(),
    /** Every theme's name, such as "Open world"; empty when the API has none. */
    val themes: List<String> = emptyList(),
    /** An adult game, whose images and description the API withholds. */
    val isAdult: Boolean = false,
    val websiteLinks: GameWebsiteLinks = GameWebsiteLinks(),
) {
    /** The shown release: the selected edition or update, otherwise the game. A share points to it. */
    val releaseId: Int get() = selectedVariant?.id ?: id
}

data class GameWebsite(
    val type: GameWebsiteType,
    val url: String,
)

data class GameWebsiteLinks(
    val websites: List<GameWebsite> = emptyList(),
    val socials: List<GameWebsite> = emptyList(),
) {
    val isEmpty: Boolean get() = websites.isEmpty() && socials.isEmpty()
}

/**
 * The backdrop at IGDB's sizes: 569 px wide ([compactUrl]), 889 px wide ([wideUrl]), 720p ([hdUrl]), and 1080p
 * ([fullHdUrl]).
 */
data class BackdropImage(
    val compactUrl: String,
    val wideUrl: String,
    val hdUrl: String,
    val fullHdUrl: String,
) {
    /**
     * The image for a backdrop drawn up to [widthPx] pixels wide: the smallest size that fills it, so a large or
     * high-density screen gets the sharpest file IGDB resizes to, and a small window no more than it shows.
     */
    fun urlFor(widthPx: Int): String =
        when {
            widthPx <= SCREENSHOT_MED_WIDTH_PX -> compactUrl
            widthPx <= SCREENSHOT_BIG_WIDTH_PX -> wideUrl
            widthPx <= P_720_WIDTH_PX -> hdUrl
            else -> fullHdUrl
        }
}

// The widths of IGDB's screenshot_med, screenshot_big and 720p sizes.
private const val SCREENSHOT_MED_WIDTH_PX = 569
private const val SCREENSHOT_BIG_WIDTH_PX = 889
private const val P_720_WIDTH_PX = 1280

data class GenreTag(
    val id: Int,
    val name: String,
)
