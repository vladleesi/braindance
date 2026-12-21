// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.models.games.GameKind
import dev.vladleesi.braindanceapp.data.repository.GameDetailsRepo
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.domain.games.OverviewHighlight
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.components.media.GameMedia
import dev.vladleesi.braindanceapp.ui.components.media.MediaGallery
import dev.vladleesi.braindanceapp.ui.components.media.MediaPosition
import dev.vladleesi.braindanceapp.ui.components.media.webEmbedUrl
import dev.vladleesi.braindanceapp.ui.viewmodels.BackdropImage
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.FactLabel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameBadge
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetails
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetailsState
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetailsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameFact
import dev.vladleesi.braindanceapp.ui.viewmodels.GameLibraryState
import dev.vladleesi.braindanceapp.ui.viewmodels.GameLibraryViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameOnList
import dev.vladleesi.braindanceapp.ui.viewmodels.GameOrigin
import dev.vladleesi.braindanceapp.ui.viewmodels.GameWebsite
import dev.vladleesi.braindanceapp.ui.viewmodels.OriginRelation
import dev.vladleesi.braindanceapp.ui.viewmodels.PlayTime
import dev.vladleesi.braindanceapp.ui.viewmodels.PlayTimeLabel
import dev.vladleesi.braindanceapp.ui.viewmodels.RecommendationsState
import dev.vladleesi.braindanceapp.ui.viewmodels.RelatedCategory
import dev.vladleesi.braindanceapp.ui.viewmodels.RelatedGame
import dev.vladleesi.braindanceapp.ui.viewmodels.RelatedGroup
import dev.vladleesi.braindanceapp.ui.viewmodels.ScoreLabel
import dev.vladleesi.braindanceapp.ui.viewmodels.VersionSelector
import dev.vladleesi.braindanceapp.utils.COMPACT_SHOWN_CHOICES
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.WIDE_SHOWN_CHOICES
import dev.vladleesi.braindanceapp.utils.foldedChoices
import dev.vladleesi.braindanceapp.utils.toSafeExternalUrl
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlin.js.JsExport

/** How a page that shows one item stands. */
@JsExport
enum class DetailPhase {
    Loading,
    Ready,

    /** The API has no such item. */
    NotFound,

    /** The first load failed; [GameView.error] says why. */
    Failed,
}

/** A kind of game release, as IGDB classifies it. */
@JsExport
enum class GameKindKey {
    GAME,
    EDITION,
    UPDATE,
    DLC,
    EXPANSION,
    PACK,
    EPISODE,
    SEASON,
    BUNDLE,
    STANDALONE_EXPANSION,
    REMAKE,
    REMASTER,
    EXPANDED_GAME,
    PORT,
    FORK,
    MOD,
    OTHER,
}

/** How a release relates to the game it belongs to: "Expansion for", "Remaster of", or "Part of". */
@JsExport
enum class OriginRelationKey {
    For,
    Of,
    PartOf,
}

@JsExport
enum class RelatedCategoryKey {
    Extras,
    OtherVersions,
    IncludedIn,
    Contents,
}

@JsExport
enum class FactKey {
    Developer,
    Publisher,
    Series,
    Modes,
    Perspective,
}

@JsExport
enum class PlayTimeKey {
    Main,
    Extra,
    Complete,
}

@JsExport
enum class BadgeKind {
    /** An adult game: the API sends no images or description for it. */
    Adult,
    CriticScore,
    UserScore,

    /** A development or store status, in [GameBadgeView.status]. */
    Status,
}

@JsExport
enum class GameStatusKey {
    Alpha,
    Beta,
    EarlyAccess,
    Offline,
    Cancelled,
    Rumored,
    Delisted,
}

@JsExport
enum class HighlightKind {
    PlayStyle,
    MainStory,
    Theme,
    Perspective,
}

@JsExport
enum class PlayStyleKey {
    SOLO,
    MULTIPLAYER,
    SOLO_AND_MULTIPLAYER,
    MMO,
    CO_OP,
    SPLIT_SCREEN,
    CO_OP_AND_SPLIT_SCREEN,
}

/** A kind of game website the page links to. */
@JsExport
enum class WebsiteKind {
    Official,
    FanWiki,
    Wikipedia,
    Facebook,
    X,
    Twitch,
    Instagram,
    YouTube,
    Reddit,
    Discord,
    Bluesky,
}

/** A store the page links to, shown with its logo. */
@JsExport
enum class StoreKey {
    PlayStationStore,
    XboxStore,
    NintendoStore,
    AppStore,
    GooglePlay,
    Steam,
    GOG,
    EpicGamesStore,
}

@JsExport
enum class MediaKind {
    Video,
    Screenshot,
}

/** A link out of the app whose [url] passed the safe-link check: HTTPS, a host, and no credentials. */
@JsExport
class WebsiteLink internal constructor(
    val kind: WebsiteKind,
    val url: String,
)

@JsExport
class StoreLink internal constructor(
    val store: StoreKey,
    /** The store's name, such as "Steam". */
    val name: String,
    val url: String,
)

@JsExport
class GenreChip internal constructor(
    val id: Int,
    val name: String,
)

/** The edition or update the page was opened for. */
@JsExport
class SelectedVariantView internal constructor(
    val id: Int,
    val name: String,
    val kind: GameKindKey,
)

/** The game this release belongs to, which the page links to at [path]. */
@JsExport
class OriginLink internal constructor(
    val kind: GameKindKey,
    val relation: OriginRelationKey,
    val gameId: Int,
    val gameName: String,
    val path: String,
)

/** One version to switch to in place. The base game has no [label]. [path] is its address once selected. */
@JsExport
class VersionChip internal constructor(
    val id: Int,
    val label: String?,
    val kind: GameKindKey,
    val selected: Boolean,
    val path: String,
)

@JsExport
class RelatedRow internal constructor(
    game: RelatedGame,
) {
    val id: Int = game.id
    val title: String = game.title
    val kind: GameKindKey = game.kind.toKey()
    val year: Int? = game.year
    val cover: ImageSources? = game.coverUrl.toSafeExternalUrl()?.let { ImageSources(it) }
    val path: String = AppPage.Game(game.id).toWebPath()
}

@JsExport
class RelatedGroupView internal constructor(
    val category: RelatedCategoryKey,
    val games: Array<RelatedRow>,
)

/**
 * One item of the media gallery, numbered within its kind ("2 of 5"). A video carries its thumbnail, its poster with
 * an HD poster that only HD uploads have, the privacy-enhanced player address to load after the user presses play,
 * and its YouTube page. A screenshot carries its thumbnail, its preview at 720p and 1080p, and the original file.
 */
@JsExport
class MediaItem internal constructor(
    item: GameMedia,
    position: MediaPosition,
    pageOrigin: String,
) {
    val kind: MediaKind = if (item is GameMedia.YouTubeVideo) MediaKind.Video else MediaKind.Screenshot
    val key: String = item.key
    val thumb: String =
        when (item) {
            is GameMedia.YouTubeVideo -> item.thumbnailUrl
            is GameMedia.Screenshot -> item.thumbnailUrl
        }
    val preview: ImageSources =
        when (item) {
            is GameMedia.YouTubeVideo -> ImageSources(item.fallbackPosterUrl)
            is GameMedia.Screenshot -> {
                val hd = item.previewUrl(P_720_WIDTH)
                ImageSources(
                    src = hd,
                    variants =
                        arrayOf(
                            ImageVariant(ImageSize.ScreenshotP720, hd),
                            ImageVariant(ImageSize.ScreenshotP1080, item.previewUrl(P_1080_WIDTH)),
                        ),
                )
            }
        }
    val hdPoster: String? = (item as? GameMedia.YouTubeVideo)?.posterUrl(HD_POSTER_WIDTH)
    val original: String? = (item as? GameMedia.Screenshot)?.originalUrl
    val embedUrl: String? = (item as? GameMedia.YouTubeVideo)?.webEmbedUrl(pageOrigin)
    val watchUrl: String? = (item as? GameMedia.YouTubeVideo)?.watchUrl
    val number: Int = position.number
    val count: Int = position.count
}

@JsExport
class FactRow internal constructor(
    val label: FactKey,
    val value: String,
)

/** A time-to-beat estimate in whole hours, with its [share] of the longest estimate, from 0 to 1. */
@JsExport
class PlayTimeRow internal constructor(
    val label: PlayTimeKey,
    val hours: Int,
    val hoursText: String,
    val share: Double,
)

@JsExport
class GameBadgeView internal constructor(
    val kind: BadgeKind,
    val score: Int?,
    val status: GameStatusKey?,
)

/** A short fact the overview leads with: a play style, the main story's hours, a theme, or a perspective. */
@JsExport
class HighlightView internal constructor(
    val kind: HighlightKind,
    val playStyle: PlayStyleKey?,
    val hours: Int?,
    val name: String?,
)

/**
 * A game's page. On an edition's or update's page, [id] is its game's and [releaseId] the release's, which share links
 * and the address name. Empty text from the API is null.
 */
@JsExport
class GamePage internal constructor(
    details: GameDetails,
    origins: WebOrigins,
) {
    val id: Int = details.id
    val releaseId: Int = details.releaseId
    val name: String = details.name
    val summary: String? = details.summary.takeIf(String::isNotBlank)
    val storyline: String? = details.storyline.takeIf(String::isNotBlank)
    val cover: ImageSources? = coverSources(details.coverImageUrl)
    val backdrop: ImageSources? = details.backdrop?.toSources()
    val releaseDate: String? = details.releaseDate?.takeIf(String::isNotBlank)
    val platforms: Array<PlatformKey> = details.platforms.map { it.toKey() }.toTypedArray()
    val platformNames: Array<String> = details.platformNames.toTypedArray()
    val developer: String? = details.developer
    val stores: Array<StoreLink> =
        details.stores
            .mapNotNull { store ->
                store.url.toSafeExternalUrl()?.let { StoreLink(StoreKey.valueOf(store.store.name), store.name, it) }
            }.toTypedArray()
    val genres: Array<GenreChip> = details.genres.map { GenreChip(it.id, it.name) }.toTypedArray()
    val selectedVariant: SelectedVariantView? =
        details.selectedVariant?.let { SelectedVariantView(it.id, it.name, it.kind.toKey()) }
    val origin: OriginLink? = details.relations.origin?.toLink()
    val versions: Array<VersionChip> = details.relations.versions?.toChips() ?: emptyArray()

    /**
     * The [versions] a folded row shows, as the apps fold it: on a [phone] the chosen one, wider six with the chosen
     * one among them, and all of them when at most one would be hidden.
     */
    fun foldedVersions(phone: Boolean): Array<VersionChip> =
        foldedChoices(
            versions.asList(),
            if (phone) COMPACT_SHOWN_CHOICES else WIDE_SHOWN_CHOICES,
            versions.indexOfFirst { it.selected },
        ).toTypedArray()

    val related: Array<RelatedGroupView> =
        details.relations.related
            .map { it.toView() }
            .toTypedArray()
    val media: Array<MediaItem> = mediaItems(details.media, origins.pageOrigin)
    val facts: Array<FactRow> =
        details.facts.rows
            .map { it.toRow() }
            .toTypedArray()
    val playTimes: Array<PlayTimeRow> =
        details.playTimes
            ?.estimates
            ?.map { it.toRow() }
            .orEmpty()
            .toTypedArray()
    val playTimeSamples: Int? = details.playTimes?.sampleCount
    val playTimeSamplesText: String? = details.playTimes?.sampleCount?.withThousandsSeparators()
    val badges: Array<GameBadgeView> = details.badges.map { it.toView() }.toTypedArray()
    val highlights: Array<HighlightView> = details.overview.map { it.toView() }.toTypedArray()
    val adult: Boolean = details.isAdult
    val websites: Array<WebsiteLink> = details.websiteLinks.websites.toLinks()
    val socials: Array<WebsiteLink> = details.websiteLinks.socials.toLinks()

    /** The address of the shown release; it replaces the current entry after a version switch. */
    val path: String = AppPage.Game(details.releaseId).toWebPath()
    val shareUrl: String? = origins.shareUrl(AppPage.Game(details.releaseId))
}

/**
 * What a game's page shows. [game] stays on screen while another version loads in place ([switchingVersion]).
 * [similar] fails without an error kind: the optional row is hidden until the page loads again.
 */
@JsExport
class GameView internal constructor(
    details: GameDetailsState,
    similar: RecommendationsState,
    origins: WebOrigins,
) {
    val phase: DetailPhase =
        when (details) {
            GameDetailsState.Loading -> DetailPhase.Loading
            is GameDetailsState.Success -> DetailPhase.Ready
            GameDetailsState.NotFound -> DetailPhase.NotFound
            is GameDetailsState.Error -> DetailPhase.Failed
        }
    val error: ErrorKind? = (details as? GameDetailsState.Error)?.error?.toKind()
    val game: GamePage? = (details as? GameDetailsState.Success)?.gameDetails?.let { GamePage(it, origins) }
    val switchingVersion: Boolean = (details as? GameDetailsState.Success)?.isSwitchingVersion == true
    val similar: Shelf<GameCard> =
        when (similar) {
            RecommendationsState.Loading -> Shelf(LoadStatus.Loading, emptyArray(), null)
            is RecommendationsState.Success ->
                if (similar.games.isEmpty()) {
                    Shelf(LoadStatus.Empty, emptyArray(), null)
                } else {
                    Shelf(LoadStatus.Ready, similar.games.map(GameCardModel::toCard).toTypedArray(), null)
                }
            RecommendationsState.Unavailable -> Shelf(LoadStatus.Failed, emptyArray(), null)
        }

    /** The page's name for the tab title, once known. */
    val title: String? = game?.name?.takeIf(String::isNotBlank)
}

/** What a game page's library buttons show. [status] is the status of a game in the collection. */
@JsExport
class GameLibraryView internal constructor(
    state: GameLibraryState,
) {
    val kind: GameLibraryKind =
        when (state) {
            GameLibraryState.Unknown -> GameLibraryKind.Unknown
            GameLibraryState.SignedOut -> GameLibraryKind.SignedOut
            GameLibraryState.Failed -> GameLibraryKind.Failed
            GameLibraryState.NotInLibrary -> GameLibraryKind.NotInLibrary
            GameLibraryState.OnWishlist -> GameLibraryKind.OnWishlist
            is GameLibraryState.InCollection -> GameLibraryKind.InCollection
        }
    val status: LibraryStatusKey? = (state as? GameLibraryState.InCollection)?.status?.toKey()
}

/** One of the player's lists a game is on, as a link to the list's page. */
@JsExport
class GameListLink internal constructor(
    list: GameOnList,
) {
    val id: String = list.id
    val name: String = list.name
    val path: String = AppPage.LibraryList(list.id).toWebPath()
}

/**
 * A game's page: its details, its versions switched in place, similar games, and the library buttons of the version
 * that shows. The [picker] belongs to this page.
 */
@JsExport
class GameScreen internal constructor(
    id: Int,
    repo: GameDetailsRepo,
    libraryRepository: LibraryRepository,
    private val origins: WebOrigins,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("game") { GameDetailsViewModel(id, repo) }
    private val shownGameId =
        viewModel.gameDetailsState
            .map { details ->
                val shown =
                    (details as? GameDetailsState.Success)
                        ?.gameDetails
                        ?.relations
                        ?.versions
                        ?.selectedId
                (shown ?: id).toLong()
            }.stateIn(viewModel.viewModelScope, SharingStarted.Eagerly, id.toLong())
    private val libraryModel = scope.viewModel("game-library") { GameLibraryViewModel(shownGameId, libraryRepository) }
    private val libraryView = DerivedView(libraryModel.state.value, ::GameLibraryView)
    private val listsView =
        DerivedView(libraryModel.lists.value) { lists -> lists.map(::GameListLink).toTypedArray() }
    private val view =
        DerivedView(viewModel.gameDetailsState.value to viewModel.recommendations.value) { (details, similar) ->
            toView(details, similar)
        }

    val state: Observable<GameView> = view.observable

    /** The library buttons: placeholders until the session is known, sign-in for a guest. */
    val library: Observable<GameLibraryView> = libraryView.observable

    /** The player's lists the game is on, for "On your lists": empty for a game on none, and until they are read. */
    val lists: Observable<Array<GameListLink>> = listsView.observable
    val picker: CollectionPicker =
        CollectionPicker(
            scope.viewModel("game-picker") { CollectionPickerViewModel(libraryRepository) },
            isDisposed = { scope.disposed },
        )

    init {
        viewModel.load()
        libraryModel.load()
        view.follow(viewModel.viewModelScope, combine(viewModel.gameDetailsState, viewModel.recommendations, ::Pair))
        libraryView.follow(viewModel.viewModelScope, libraryModel.state)
        listsView.follow(viewModel.viewModelScope, libraryModel.lists)
    }

    /** Adds the game to the wishlist, or takes it off. Does nothing for a game in the collection or a guest. */
    fun toggleWishlist() {
        if (!scope.disposed) libraryModel.toggleWishlist()
    }

    /** Reads the game's standing again after it could not be read. */
    fun retryLibrary() {
        if (!scope.disposed) libraryModel.retry()
    }

    /** The game the library buttons act on now, which follows a version switch. */
    val libraryGameId: Int get() = shownGameId.value.toInt()

    /** Shows the version [id] in place, as the version chips switch them. */
    fun showVersion(id: Int) {
        if (!scope.disposed && id.isWholeId()) viewModel.showVersion(id)
    }

    /** Whether the version [id] has loaded on this page, so [showVersion] shows it at once, with no request. */
    fun isVersionLoaded(id: Int): Boolean = !scope.disposed && id.isWholeId() && viewModel.hasLoaded(id)

    /** Loads the page again after it failed. */
    fun retry() {
        if (!scope.disposed && viewModel.gameDetailsState.value is GameDetailsState.Error) viewModel.refresh()
    }

    fun dispose() = scope.dispose()

    private fun toView(
        details: GameDetailsState,
        similar: RecommendationsState,
    ): GameView = GameView(details, similar, origins)
}

internal fun GameKind.toKey(): GameKindKey = GameKindKey.valueOf(name)

private fun GameOrigin.toLink(): OriginLink =
    OriginLink(
        kind = kind.toKey(),
        relation =
            when (relation) {
                OriginRelation.FOR -> OriginRelationKey.For
                OriginRelation.OF -> OriginRelationKey.Of
                OriginRelation.PART_OF -> OriginRelationKey.PartOf
            },
        gameId = gameId,
        gameName = gameName,
        path = AppPage.Game(gameId).toWebPath(),
    )

private fun VersionSelector.toChips(): Array<VersionChip> =
    options
        .map { option ->
            VersionChip(
                id = option.id,
                label = option.label,
                kind = option.kind.toKey(),
                selected = option.id == selectedId,
                path = AppPage.Game(option.id).toWebPath(),
            )
        }.toTypedArray()

private fun RelatedGroup.toView(): RelatedGroupView =
    RelatedGroupView(
        category =
            when (category) {
                RelatedCategory.EXTRAS -> RelatedCategoryKey.Extras
                RelatedCategory.OTHER_VERSIONS -> RelatedCategoryKey.OtherVersions
                RelatedCategory.INCLUDED_IN -> RelatedCategoryKey.IncludedIn
                RelatedCategory.CONTENTS -> RelatedCategoryKey.Contents
            },
        games = games.map(::RelatedRow).toTypedArray(),
    )

private fun GameFact.toRow(): FactRow =
    FactRow(
        label =
            when (labelKey) {
                FactLabel.Developer -> FactKey.Developer
                FactLabel.Publisher -> FactKey.Publisher
                FactLabel.Series -> FactKey.Series
                FactLabel.Modes -> FactKey.Modes
                FactLabel.Perspective -> FactKey.Perspective
            },
        value = value,
    )

private fun PlayTime.toRow(): PlayTimeRow {
    val label =
        when (labelKey) {
            PlayTimeLabel.Main -> PlayTimeKey.Main
            PlayTimeLabel.Extra -> PlayTimeKey.Extra
            PlayTimeLabel.Complete -> PlayTimeKey.Complete
        }
    val whole = hours.toHoursInt()
    return PlayTimeRow(label, whole, whole.withThousandsSeparators(), relativeLength.toDouble())
}

private fun Long.toHoursInt(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

private fun List<GameWebsite>.toLinks(): Array<WebsiteLink> =
    mapNotNull { website ->
        website.url.toSafeExternalUrl()?.let { WebsiteLink(WebsiteKind.valueOf(website.type.name), it) }
    }.toTypedArray()

private fun GameBadge.toView(): GameBadgeView =
    when (this) {
        GameBadge.Adult -> GameBadgeView(BadgeKind.Adult, null, null)
        is GameBadge.Score ->
            GameBadgeView(
                kind =
                    when (labelKey) {
                        ScoreLabel.Critic -> BadgeKind.CriticScore
                        ScoreLabel.User -> BadgeKind.UserScore
                    },
                score = score,
                status = null,
            )
        is GameBadge.Status -> GameBadgeView(BadgeKind.Status, null, GameStatusKey.valueOf(name))
    }

private fun OverviewHighlight.toView(): HighlightView =
    when (this) {
        is OverviewHighlight.PlayStyle -> HighlightView(HighlightKind.PlayStyle, PlayStyleKey.valueOf(name), null, null)
        is OverviewHighlight.MainStory -> HighlightView(HighlightKind.MainStory, null, hours.toHoursInt(), null)
        is OverviewHighlight.Theme -> HighlightView(HighlightKind.Theme, null, null, name)
        is OverviewHighlight.Perspective -> HighlightView(HighlightKind.Perspective, null, null, name)
    }

// The sizes of IGDB's screenshot addresses: 569 wide (med), 889 (big), 1280 (720p), 1920 (1080p), and 3840 (1080p at
// IGDB's documented double density, `_2x`), which a large or high-density window needs to show the backdrop sharp.
private fun BackdropImage.toSources(): ImageSources =
    ImageSources(
        src = wideUrl,
        variants =
            listOfNotNull(
                ImageVariant(ImageSize.ScreenshotMed, compactUrl),
                ImageVariant(ImageSize.ScreenshotBig, wideUrl),
                ImageVariant(ImageSize.ScreenshotP720, hdUrl),
                ImageVariant(ImageSize.ScreenshotP1080, fullHdUrl),
                fullHdUrl.doubleDensityOrNull()?.let { ImageVariant(ImageSize.ScreenshotP1080Double, it) },
            ).toTypedArray(),
    )

/** IGDB's double-density form of a 1080p image address, or null when [this] is not one. */
private fun String.doubleDensityOrNull(): String? {
    val size = "/${CoverSize.P_1080.size}/"
    return takeIf { size in it }?.replace(size, "/${CoverSize.P_1080.size}_2x/")
}

private fun mediaItems(
    gallery: MediaGallery,
    pageOrigin: String,
): Array<MediaItem> =
    gallery.items
        .mapIndexed { index, item -> MediaItem(item, gallery.positionInKind(index), pageOrigin) }
        .toTypedArray()

// A width above the fallback poster's 480 asks for the HD poster; one above 1280 asks for the 1080p screenshot.
private const val HD_POSTER_WIDTH = 1280
private const val P_720_WIDTH = 1280
private const val P_1080_WIDTH = 1920
