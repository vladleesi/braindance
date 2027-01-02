// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.ShareTarget
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_details_loading
import dev.vladleesi.braindanceapp.resources.game_details_not_found
import dev.vladleesi.braindanceapp.resources.game_details_screen_similar_games
import dev.vladleesi.braindanceapp.resources.game_details_show_all
import dev.vladleesi.braindanceapp.resources.game_details_show_fewer
import dev.vladleesi.braindanceapp.system.isLargeWindow
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.components.BackOnlyFrame
import dev.vladleesi.braindanceapp.ui.components.CarouselSection
import dev.vladleesi.braindanceapp.ui.components.DisclosureButton
import dev.vladleesi.braindanceapp.ui.components.ErrorScreen
import dev.vladleesi.braindanceapp.ui.components.FullWindowOverlay
import dev.vladleesi.braindanceapp.ui.components.GameCard
import dev.vladleesi.braindanceapp.ui.components.GameCardSkeleton
import dev.vladleesi.braindanceapp.ui.components.HeroTopAppBar
import dev.vladleesi.braindanceapp.ui.components.SectionError
import dev.vladleesi.braindanceapp.ui.components.media.MediaGallery
import dev.vladleesi.braindanceapp.ui.components.media.MediaGalleryState
import dev.vladleesi.braindanceapp.ui.components.media.MediaViewer
import dev.vladleesi.braindanceapp.ui.components.media.rememberMediaGalleryState
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.pageSidePadding
import dev.vladleesi.braindanceapp.ui.components.pageWidth
import dev.vladleesi.braindanceapp.ui.components.userMessage
import dev.vladleesi.braindanceapp.ui.library.GameLibraryButtons
import dev.vladleesi.braindanceapp.ui.library.GameLibraryPicker
import dev.vladleesi.braindanceapp.ui.library.GameLogEditorHost
import dev.vladleesi.braindanceapp.ui.library.GameLogPlace
import dev.vladleesi.braindanceapp.ui.library.GameLogSection
import dev.vladleesi.braindanceapp.ui.library.rememberGameLibraryController
import dev.vladleesi.braindanceapp.ui.library.rememberGameLogController
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.ParentPlatformType
import dev.vladleesi.braindanceapp.utils.openExternalUrl
import dev.vladleesi.braindanceapp.utils.placeholder
import dev.vladleesi.braindanceapp.utils.smoothResize
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Duration.Companion.milliseconds

private const val SIMILAR_GAME_CONTENT_TYPE = "similar_game"
private const val RELEASE_HEADER_RESIZE_MILLIS = 180

/** Related releases shown before "Show all". */
private const val RELATED_COLLAPSED = 4

// Related rows side by side: as many as fit, each at least this wide, in a section at most this wide.
private val RelatedMaxWidth = 900.dp
private val SimilarCardWidth = 128.dp

// The placeholders of a page whose details are on their way.
private val LibraryActionsPlaceWidth = 200.dp
private val CardsPlaceHeight = 160.dp
private const val HEADING_PLACE_FRACTION = 0.4f
private const val OVERVIEW_PLACE_LINES = 3
private const val MEDIA_PLACE_RATIO = 16f / 9f

@Composable
fun GameDetailsScreen(
    route: GameDetailsRoute,
    modifier: Modifier,
) {
    val viewModel: GameDetailsViewModel =
        // Scoped to this navigation entry, which clears it when the screen is popped. A version switch keeps the entry
        // (see GameDetailsRoute.page), so the ViewModel stays and switches the version in place.
        koinViewModel(parameters = { parametersOf(route.id) })

    val navigator = LocalNavigator.current

    val state by viewModel.gameDetailsState.collectAsStateWithLifecycle()
    val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()

    // The ViewModel loads once per entry; later calls do nothing until a refresh. A new ID is a version switch, also
    // when Back or Forward in a browser restores another version of this page.
    LaunchedEffect(route.id) {
        viewModel.load()
        viewModel.showVersion(route.id)
    }

    val library = rememberGameLibraryController(viewModel)
    val log = rememberGameLogController(viewModel)

    Box(modifier = Modifier.fillMaxSize()) {
        GameDetailsContent(
            state = state,
            recommendations = recommendations,
            modifier = modifier,
            onBack = { navigator.goBack() },
            onRetry = { viewModel.refresh() },
            onOpenGame = { id -> navigator.open(GameDetailsRoute(id)) },
            // Versions share one page and change its address in place without adding a Back step.
            onSelectVersion = { id -> navigator.replace(route.withVersion(id)) },
            libraryActions = { shown, switching ->
                GameLibraryButtons(library, shown, switching) { collected ->
                    GameLogSection(log, collected)
                }
            },
            logPlace = { shimmer -> GameLogPlace(library, shimmer) },
        )
        GameLibraryPicker(library)
        GameLogEditorHost(log, fallbackFocus = library.primaryFocus)
    }
}

@Suppress("LongParameterList")
@Composable
internal fun GameDetailsContent(
    state: GameDetailsState,
    recommendations: RecommendationsState,
    modifier: Modifier,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenGame: (Int) -> Unit,
    onSelectVersion: (Int) -> Unit,
    libraryActions: @Composable (details: GameDetails, switching: Boolean) -> Unit,
    logPlace: @Composable (shimmer: Boolean) -> Unit = {},
) {
    val error = (state as? GameDetailsState.Error)?.error
    val details =
        when (state) {
            is GameDetailsState.Success -> state.gameDetails
            is GameDetailsState.Loading -> state.preview ?: UnnamedGame
            is GameDetailsState.Error -> state.preview
            GameDetailsState.NotFound -> null
        }
    if (details == null) {
        BackOnlyFrame(onBack = onBack, modifier = modifier) { content ->
            ErrorScreen(
                errorMessage = error?.userMessage() ?: stringResource(Res.string.game_details_not_found),
                modifier = content,
                onRetry = onRetry,
            )
        }
        return
    }
    // One call from the first frame to the loaded page, so the cover and the title stay the same ones.
    GameDetailsPage(
        details = details,
        loading = state is GameDetailsState.Loading,
        switching = (state as? GameDetailsState.Success)?.isSwitchingVersion == true,
        error = error,
        recommendations = recommendations,
        modifier = modifier,
        onBackButtonPressed = onBack,
        onRetry = onRetry,
        onOpenGame = onOpenGame,
        onSelectVersion = onSelectVersion,
        libraryActions = libraryActions,
        logPlace = logPlace,
    )
}

/** Stands in for a game no card has told about yet: its page is all placeholders until the details arrive. */
private val UnnamedGame =
    GameDetails(
        id = 0,
        name = "",
        summary = "",
        storyline = "",
        coverImageUrl = "",
        backdrop = null,
        expectsBackdrop = true,
        releaseDate = null,
        platforms = emptyList(),
        stores = emptyList(),
        genres = emptyList(),
    )

/**
 * The game's page. While [loading], [details] hold what a card already told, and placeholders keep the places of the
 * rest. After a failure ([error]) the message takes the body's place under the same hero. While [switching], another
 * version's details are on their way.
 */
@Suppress("LongParameterList", "LongMethod")
@Composable
private fun GameDetailsPage(
    details: GameDetails,
    loading: Boolean,
    switching: Boolean,
    error: DataError?,
    recommendations: RecommendationsState,
    modifier: Modifier,
    onBackButtonPressed: () -> Unit,
    onRetry: () -> Unit,
    onOpenGame: (Int) -> Unit,
    onSelectVersion: (Int) -> Unit,
    libraryActions: @Composable (details: GameDetails, switching: Boolean) -> Unit,
    logPlace: @Composable (shimmer: Boolean) -> Unit,
) {
    val uriHandler = LocalUriHandler.current

    // What the page saves starts with the details. The placeholders are shorter than the page, so a restored page that
    // scrolled among them would lose its place.
    val loaded = !loading && error == null
    val placesScroll = remember { ScrollState(initial = 0) }
    val scrollState = if (loaded) rememberScrollState(initial = placesScroll.value) else placesScroll
    val isLargeWindow = isLargeWindow()
    val gutter = pageGutter()
    // Placeholders stand in for the release's own details only when a version takes a moment to load, so a fast
    // switch does not flash them; the selected chip already responds at once.
    val loadingRelease = rememberDelayedLoading(switching)
    // The page's own first load keeps the places from the first frame and shimmers only when it takes a moment.
    val shimmer = rememberDelayedLoading(loading)
    // Shared by the gallery and its full-screen viewer, and kept at the screen so the viewer stays open however far
    // the list scrolls and across recreation.
    val media = if (loaded) rememberMediaGalleryState(details.media) else null
    var overPicture by remember { mutableStateOf(details.backdrop != null) }
    val watchOnYouTube: (GameMedia.YouTubeVideo) -> Unit = { video -> uriHandler.openExternalUrl(video.watchUrl) }

    Box(modifier.fillMaxSize()) {
        // The page has a bounded body with lazy horizontal galleries. ScrollState uses its measured height,
        // including expanded text and related rows.
        Column(Modifier.fillMaxSize().verticalScroll(scrollState)) {
            // New edition titles and wrapped version chips can change the hero's height. Its width is fixed first, so
            // only the height eases: a page that widens, as when the device rotates, takes the hero along at once.
            Column(Modifier.fillMaxWidth().animateContentSize(tween(RELEASE_HEADER_RESIZE_MILLIS))) {
                GameDetailsHero(
                    details = details,
                    expanded = isLargeWindow,
                    // The hero is the first thing in the page, so the page's scroll is how far it has moved.
                    scrolledPx = { scrollState.value },
                    libraryActions = {
                        if (details.name.isEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3 - Dimens.micro)) {
                                LibraryActionsPlace(shimmer)
                                logPlace(shimmer)
                            }
                        } else {
                            libraryActions(details, switching)
                        }
                    },
                    versions =
                        details.relations.versions?.let { selector ->
                            {
                                HeroEditions(
                                    selector = selector,
                                    compact = !isLargeWindow,
                                    onSelect = onSelectVersion,
                                )
                            }
                        },
                    // Genres become chips once Discover can browse by genre; until then they are plain tags.
                    onGenreClick = null,
                    relation =
                        details.relations.origin?.let { origin ->
                            { OriginLine(origin = origin, onOpenGame = onOpenGame) }
                        },
                    loadingRelease = loadingRelease,
                    waiting = loading,
                    shimmer = shimmer,
                    onPictureShown = { overPicture = it },
                )
            }
            if (loading) DetailsBodyPlaces(gutter, shimmer)
            if (error != null) {
                SectionError(
                    message = error.userMessage(),
                    onRetry = onRetry,
                    modifier = Modifier.pageColumn(gutter).padding(top = Dimens.space8 - Dimens.space1),
                )
            }
            if (media != null) {
                // The chosen tab and whether it shows every release, kept per page across recreation.
                var relatedCategory by rememberSaveable(details.id) { mutableStateOf<String?>(null) }
                var relatedExpanded by rememberSaveable(details.id) { mutableStateOf(false) }
                key(details.releaseId) {
                    DetailsBody(
                        details = details,
                        media = media,
                        gutter = gutter,
                        placeholder = loadingRelease,
                        onWatchOnYouTube = watchOnYouTube,
                        onOpenLink = { uriHandler.openExternalUrl(it) },
                        scrollState = scrollState,
                        hasRelated =
                            details.relations.related
                                .isNotEmpty(),
                        related = {
                            RelatedReleases(
                                groups = details.relations.related,
                                category = relatedCategory,
                                expanded = relatedExpanded,
                                onCategoryChange = { category ->
                                    relatedCategory = category.name
                                    relatedExpanded = false
                                },
                                onToggleExpanded = { relatedExpanded = !relatedExpanded },
                                onGameClick = onOpenGame,
                            )
                        },
                        similar = { shelfModifier ->
                            SimilarGames(recommendations, gutter, shelfModifier, onOpenGame)
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(Dimens.space18))
        }
        HeroTopAppBar(
            title = details.name,
            shareTarget =
                ShareTarget
                    .Game(
                        id = details.releaseId,
                        name = details.name,
                    ).takeIf { details.name.isNotEmpty() },
            onBack = onBackButtonPressed,
            scrolledPx = { scrollState.value },
            subtitle = details.releaseDate.orEmpty(),
            titleStyle = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.SemiBold),
            overPicture = overPicture,
        )
    }
    if (media?.isViewerOpen == true) {
        FullWindowOverlay {
            MediaViewer(state = media, gameName = details.name)
        }
    }
}

/** The place of your row while the page does not know the game. */
@Composable
private fun LibraryActionsPlace(shimmer: Boolean) {
    Box(
        Modifier
            .size(width = LibraryActionsPlaceWidth, height = Dimens.touchMin)
            .placeholder(visible = shimmer, shape = CornerShapes.pill),
    )
}

/** The places of the overview, the media and the cards while the details load, spaced as [DetailsBody] spaces them. */
@Composable
private fun DetailsBodyPlaces(
    gutter: Dp,
    shimmer: Boolean,
) {
    val label = stringResource(Res.string.game_details_loading)
    Column(
        modifier =
            Modifier
                .padding(top = Dimens.space8 - Dimens.space1)
                .semantics {
                    contentDescription = label
                    liveRegion = LiveRegionMode.Polite
                },
        verticalArrangement = Arrangement.spacedBy(Dimens.space10),
    ) {
        val readingColumn = Modifier.pageColumn(gutter).widthIn(max = Dimens.readableTextWidth)
        Column(readingColumn, verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
            LinePlace(productType.h2Mobile, HEADING_PLACE_FRACTION, shimmer)
            repeat(OVERVIEW_PLACE_LINES) { LinePlace(MaterialTheme.typography.body1, 1f, shimmer) }
        }
        Box(readingColumn) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(MEDIA_PLACE_RATIO)
                    .placeholder(visible = shimmer, shape = CornerShapes.small),
            )
        }
        Box(readingColumn) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(CardsPlaceHeight)
                    .placeholder(visible = shimmer, shape = CornerShapes.large),
            )
        }
    }
}

/**
 * The page under the hero, in one column: overview, media, the cards (where to buy, time to beat, about),
 * storyline, related releases, and similar games, 40 dp apart.
 *
 * [related] shows linked releases when [hasRelated] is true.
 * [similar] draws the recommended games shelf with the modifier supplied by the layout.
 */
@Suppress("LongParameterList")
@Composable
private fun DetailsBody(
    details: GameDetails,
    media: MediaGalleryState,
    gutter: Dp,
    placeholder: Boolean,
    onWatchOnYouTube: (GameMedia.YouTubeVideo) -> Unit = {},
    onOpenLink: (String) -> Unit = {},
    scrollState: ScrollState? = null,
    hasRelated: Boolean = false,
    related: @Composable () -> Unit = {},
    similar: @Composable (modifier: Modifier) -> Unit = {},
) {
    val overview =
        @Composable {
            GameOverview(
                details.summary,
                details.overview,
                placeholder = placeholder,
                adult = details.isAdult,
            )
        }
    val storyline = @Composable { GameStoryline(details.storyline, placeholder = placeholder) }
    val rail =
        @Composable {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
                if (details.stores.isNotEmpty()) {
                    WhereToBuyCard(details.stores, onOpenLink, placeholder = placeholder)
                }
                details.playTimes?.let { TimeToBeatCard(it, placeholder = placeholder) }
                if (!details.facts.isEmpty || !details.websiteLinks.isEmpty) {
                    GameAbout(details.facts, details.websiteLinks, onOpenLink, placeholder = placeholder)
                }
            }
        }
    val hasRail =
        details.stores.isNotEmpty() ||
            details.playTimes != null ||
            !details.facts.isEmpty ||
            !details.websiteLinks.isEmpty
    val hasOverview = details.summary.isNotBlank() || details.overview.isNotEmpty() || details.isAdult
    Column(
        modifier = Modifier.padding(top = Dimens.space8 - Dimens.space1),
        verticalArrangement = Arrangement.spacedBy(Dimens.space10),
    ) {
        val readingColumn = Modifier.pageColumn(gutter).widthIn(max = Dimens.readableTextWidth)
        if (hasOverview) Column(readingColumn) { overview() }
        if (!media.gallery.isEmpty) {
            DetailsMedia(
                details.name,
                media,
                gutter,
                placeholder,
                onWatchOnYouTube,
                modifier = Modifier.pageWidth(gutter),
                scrollState = scrollState,
            )
        }
        if (hasRail) Column(readingColumn) { rail() }
        if (details.storyline.isNotEmpty()) Column(readingColumn) { storyline() }
        if (hasRelated) Column(Modifier.pageColumn(gutter)) { related() }
        // The only sideways shelf on the page: edge to edge, scrolling through the gutter.
        similar(Modifier)
    }
}

@Composable
private fun DetailsMedia(
    gameName: String,
    media: MediaGalleryState,
    gutter: Dp,
    placeholder: Boolean,
    onWatchOnYouTube: (GameMedia.YouTubeVideo) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState? = null,
) {
    MediaGallery(
        state = media,
        gameName = gameName,
        onWatchOnYouTube = onWatchOnYouTube,
        modifier = modifier,
        placeholder = placeholder,
        horizontalPadding = gutter,
        // Measured from the window's top.
        coveredTop = Dimens.backTopBarHeightWithInsets,
        scrollState = scrollState,
    )
}

// How long a version switch may take before placeholders replace the shown release: below it, the new details
// simply appear; above it, the wait is visible.
private val RELEASE_SKELETON_DELAY = 150.milliseconds

/** True once [loading] has lasted [RELEASE_SKELETON_DELAY], and false as soon as it ends. */
@Composable
internal fun rememberDelayedLoading(loading: Boolean): Boolean {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        if (loading) {
            delay(RELEASE_SKELETON_DELAY)
            shown = true
        } else {
            shown = false
        }
    }
    return loading && shown
}

/**
 * One section for every related release: the "Related" heading, tabs when there are several kinds, then the selected
 * kind as rows, one per line, within [RelatedMaxWidth]. The API caps each group. A missing [category] opens the first
 * kind.
 */
@Suppress("LongParameterList")
@Composable
private fun RelatedReleases(
    groups: List<RelatedGroup>,
    category: String?,
    expanded: Boolean,
    onCategoryChange: (RelatedCategory) -> Unit,
    onToggleExpanded: () -> Unit,
    onGameClick: (Int) -> Unit,
) {
    val group = groups.firstOrNull { it.category.name == category } ?: groups.firstOrNull() ?: return
    Column(
        modifier = Modifier.widthIn(max = RelatedMaxWidth),
        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        RelatedHeader(groups = groups, selected = group.category, onSelect = onCategoryChange)
        Box(modifier = Modifier.fillMaxWidth()) {
            RelatedGrid(
                games = group.games,
                columns = 1,
                expanded = expanded,
                dividers = true,
                onToggleExpanded = onToggleExpanded,
                onGameClick = onGameClick,
            )
        }
    }
}

/** Related releases in [columns], and "Show all N" while some are hidden: collapsed, the first [RELATED_COLLAPSED]. */
@Suppress("LongParameterList")
@Composable
private fun RelatedGrid(
    games: List<RelatedGame>,
    columns: Int,
    expanded: Boolean,
    dividers: Boolean,
    onToggleExpanded: () -> Unit,
    onGameClick: (Int) -> Unit,
) {
    val collapsed = maxOf(RELATED_COLLAPSED, columns)
    val shown = if (expanded) games else games.take(collapsed)
    Column(Modifier.smoothResize()) {
        shown.chunked(columns).forEachIndexed { index, line ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space6)) {
                line.forEach { game ->
                    key(game.id) {
                        RelatedGameRow(
                            game = game,
                            onClick = onGameClick,
                            divider = dividers && index > 0,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                repeat(columns - line.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
        if (games.size > collapsed) {
            DisclosureButton(
                label =
                    if (expanded) {
                        stringResource(Res.string.game_details_show_fewer)
                    } else {
                        stringResource(Res.string.game_details_show_all, games.size)
                    },
                expanded = expanded,
                onClick = onToggleExpanded,
            )
        }
    }
}

/**
 * Similar games on one line that scrolls sideways, while they load and once there are any; a failure hides the section
 * instead. [gutter] insets the heading and the first cover from the shelf's edge.
 */
@Composable
private fun SimilarGames(
    recommendations: RecommendationsState,
    gutter: Dp,
    modifier: Modifier,
    onGameClick: (Int) -> Unit,
) {
    val showRecommendations =
        recommendations is RecommendationsState.Loading ||
            (recommendations is RecommendationsState.Success && recommendations.games.isNotEmpty())
    if (!showRecommendations) return
    val title = stringResource(Res.string.game_details_screen_similar_games)
    val sectionState =
        remember(recommendations) {
            when (recommendations) {
                is RecommendationsState.Success -> SectionState.Success(recommendations.games)
                else -> SectionState.Loading
            }
        }
    val cardModifier = Modifier.width(SimilarCardWidth)
    // Edge to edge: the shelf fills the window's width, and its heading and first cover sit on the page column's edge,
    // so covers scroll out through both margins.
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        CarouselSection(
            title = title,
            state = sectionState,
            // Never shown: the section has no error state.
            onRetry = {},
            skeleton = { GameCardSkeleton(showTitle = true, showLabel = false, modifier = cardModifier) },
            modifier = Modifier.fillMaxWidth(),
            horizontalPadding = pageSidePadding(maxWidth, gutter),
        ) { games ->
            items(games, key = { game -> game.id }, contentType = { SIMILAR_GAME_CONTENT_TYPE }) { game ->
                GameCard(
                    card = game,
                    onClick = onGameClick,
                    showTitle = true,
                    showLabel = false,
                    modifier = cardModifier,
                )
            }
        }
    }
}

private const val PREVIEW_CRITIC_SCORE = 86
private const val PREVIEW_EXPANSION_ID = 3
private const val PREVIEW_RELEASE_YEAR = 2026
private const val PREVIEW_NORTHBOUND_ID = 4
private const val PREVIEW_LAST_BEACON_ID = 5

private val PreviewDetails =
    GameDetails(
        id = 1,
        name = "Signal Valley",
        summary = "Explore a remote valley where ruins hold clues to the people who lived there.",
        storyline = "A radio signal leads a surveyor to a mountain town abandoned decades ago.",
        coverImageUrl = "",
        backdrop = null,
        releaseDate = "October 8, 2026",
        platforms = listOf(ParentPlatformType.PC, ParentPlatformType.PlayStation, ParentPlatformType.Xbox),
        stores = emptyList(),
        websiteLinks =
            GameWebsiteLinks(
                websites = listOf(GameWebsite(GameWebsiteType.Official, "https://example.com/game")),
                socials = listOf(GameWebsite(GameWebsiteType.Reddit, "https://example.com/community")),
            ),
        genres = listOf(GenreTag(1, "Adventure"), GenreTag(2, "Puzzle")),
        badges = listOf(GameBadge.Score(ScoreLabel.Critic, PREVIEW_CRITIC_SCORE)),
        facts = GameFactsModel(rows = listOf(GameFact(FactLabel.Developer, "Sample Studio"))),
        playTimes =
            GamePlayTimes(
                estimates =
                    listOf(
                        PlayTime(PlayTimeLabel.Main, hours = 12, relativeLength = 0.5f),
                        PlayTime(PlayTimeLabel.Complete, hours = 24, relativeLength = 1f),
                    ),
                sampleCount = 42,
            ),
        relations =
            GameRelations(
                versions =
                    VersionSelector(
                        options =
                            listOf(
                                VersionOption(id = 1, label = null, kind = GameKind.GAME),
                                VersionOption(id = 2, label = "Deluxe Edition", kind = GameKind.EDITION),
                            ),
                        selectedId = 1,
                    ),
                related =
                    listOf(
                        RelatedGroup(
                            category = RelatedCategory.EXTRAS,
                            games =
                                listOf(
                                    RelatedGame(
                                        id = PREVIEW_EXPANSION_ID,
                                        title = "Signal Valley: High Pass",
                                        kind = GameKind.EXPANSION,
                                        year = PREVIEW_RELEASE_YEAR,
                                        coverUrl = "",
                                    ),
                                ),
                        ),
                    ),
            ),
    )

private val PreviewKnownGame = UnnamedGame.copy(id = 1, name = "Signal Valley")

private val PreviewRecommendations =
    RecommendationsState.Success(
        listOf(
            GameCardModel(PREVIEW_NORTHBOUND_ID, "Northbound", ""),
            GameCardModel(PREVIEW_LAST_BEACON_ID, "Last Beacon", ""),
        ),
    )

@Preview(name = "Phone", group = "Game details", widthDp = 390, heightDp = 844)
@Preview(name = "Tablet", group = "Game details", widthDp = 768, heightDp = 1024)
@Composable
internal fun GameDetailsScreenPreview() {
    PreviewGameDetailsContent(GameDetailsState.Success(PreviewDetails), PreviewRecommendations)
}

@Preview(name = "Adult game", group = "Game details", widthDp = 390, heightDp = 844)
@Composable
internal fun GameDetailsAdultPreview() {
    val details =
        PreviewDetails.copy(
            name = "Sample adult game",
            summary = "",
            storyline = "",
            badges = listOf(GameBadge.Adult),
            relations = GameRelations(),
            isAdult = true,
            websiteLinks = GameWebsiteLinks(),
        )
    PreviewGameDetailsContent(GameDetailsState.Success(details))
}

@Preview(name = "Loading", group = "Game details", widthDp = 390, heightDp = 844)
@Composable
internal fun GameDetailsLoadingPreview() {
    PreviewGameDetailsContent(GameDetailsState.Loading(PreviewKnownGame), RecommendationsState.Loading)
}

@Preview(name = "Loading an unknown game", group = "Game details", widthDp = 390, heightDp = 844)
@Composable
internal fun GameDetailsUnknownLoadingPreview() {
    PreviewGameDetailsContent(GameDetailsState.Loading(), RecommendationsState.Loading)
}

@Preview(name = "Network error of a known game", group = "Game details", widthDp = 390, heightDp = 844)
@Composable
internal fun GameDetailsKnownErrorPreview() {
    PreviewGameDetailsContent(GameDetailsState.Error(DataError.Network, PreviewKnownGame))
}

@Preview(name = "Not found", group = "Game details", widthDp = 390, heightDp = 844)
@Composable
internal fun GameDetailsNotFoundPreview() {
    PreviewGameDetailsContent(GameDetailsState.NotFound)
}

@Preview(name = "Network error", group = "Game details", widthDp = 390, heightDp = 844)
@Composable
internal fun GameDetailsErrorPreview() {
    PreviewGameDetailsContent(GameDetailsState.Error(DataError.Network))
}

@Composable
private fun PreviewGameDetailsContent(
    state: GameDetailsState,
    recommendations: RecommendationsState = RecommendationsState.Unavailable,
) {
    BraindanceTheme {
        GameDetailsContent(
            state = state,
            recommendations = recommendations,
            modifier = Modifier.background(background),
            onBack = {},
            onRetry = {},
            onOpenGame = {},
            onSelectVersion = {},
            libraryActions = { _, _ -> },
        )
    }
}

@Preview(name = "Details body", group = "Game details", widthDp = 390)
@Composable
internal fun DetailsBodyPreview() {
    BraindanceTheme {
        DetailsBody(
            details = PreviewDetails,
            media = rememberMediaGalleryState(PreviewDetails.media),
            gutter = Dimens.space4,
            placeholder = false,
        )
    }
}
