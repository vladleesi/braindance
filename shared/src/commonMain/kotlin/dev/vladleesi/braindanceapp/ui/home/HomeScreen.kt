// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import Bell
import Search
import Star
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.TopCenter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.discover_search_placeholder
import dev.vladleesi.braindanceapp.resources.home_notifications_coming_soon
import dev.vladleesi.braindanceapp.resources.home_recommendations_short
import dev.vladleesi.braindanceapp.resources.home_recommendations_title
import dev.vladleesi.braindanceapp.resources.home_screen_popular_latest_giveaways
import dev.vladleesi.braindanceapp.resources.home_screen_popular_most_anticipated
import dev.vladleesi.braindanceapp.resources.home_screen_popular_right_now
import dev.vladleesi.braindanceapp.system.isLargeWindow
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.components.CarouselSection
import dev.vladleesi.braindanceapp.ui.components.ComingSoonAction
import dev.vladleesi.braindanceapp.ui.components.ComingSoonCard
import dev.vladleesi.braindanceapp.ui.components.GamesShelf
import dev.vladleesi.braindanceapp.ui.components.LabelledCardWidth
import dev.vladleesi.braindanceapp.ui.components.LastScene
import dev.vladleesi.braindanceapp.ui.components.ProfileButton
import dev.vladleesi.braindanceapp.ui.components.ProjectLinks
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.StatusBarOverlay
import dev.vladleesi.braindanceapp.ui.components.SupportingPaneWidth
import dev.vladleesi.braindanceapp.ui.components.TitleCardWidth
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.pageWidth
import dev.vladleesi.braindanceapp.ui.components.rememberProjectLinks
import dev.vladleesi.braindanceapp.ui.components.topBarActionInset
import dev.vladleesi.braindanceapp.ui.events.EventCardModel
import dev.vladleesi.braindanceapp.ui.events.EventsCarousel
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayCard
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayCardSkeleton
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.icons.BraindanceMark
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.observePointerType
import dev.vladleesi.braindanceapp.utils.rememberLazyCacheWindow
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.random.Random

private const val STATUS_BAR_SCRIM_ALPHA = 0.8f
private const val SHELF_CONTENT_TYPE = "shelf"

private val RecommendedShort = Res.string.home_recommendations_short
private val WidgetRowMinWidth = SupportingPaneWidth * 2 + Dimens.space4

/**
 * Home: an Ink hero, a placeholder for a planned feature, and shelves of games, giveaways, and events that swipe
 * sideways.
 */
@Composable
fun HomeScreen(
    modifier: Modifier,
    viewModel: HomeViewModel = koinViewModel(),
    links: ProjectLinks = rememberProjectLinks(),
) {
    val trendingNow by viewModel.trendingNow.collectAsStateWithLifecycle()
    val mostAnticipated by viewModel.mostAnticipated.collectAsStateWithLifecycle()
    val giveaways by viewModel.giveaways.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val releasingThisWeek by viewModel.releasingThisWeek.collectAsStateWithLifecycle()

    // Loads only on first navigation; switching layouts does not reload.
    LaunchedEffect(Unit) { viewModel.load() }
    // A section that failed while the app was away would otherwise stay failed until its Retry or a cold start.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.appStopped() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.appResumed() }

    val state = HomeState(trendingNow, releasingThisWeek, mostAnticipated, giveaways, events)
    val giveawayTotal by viewModel.giveawayTotal.collectAsStateWithLifecycle()
    MobileHome(state, rememberHomeBanner(state, giveawayTotal), viewModel, links, modifier)
}

/** What Home shows, read from the [HomeViewModel]'s sections. */
@Immutable
internal data class HomeState(
    val trendingNow: SectionState<GameCardModel>,
    val releasingThisWeek: SectionState<ReleaseDay>,
    val mostAnticipated: SectionState<GameCardModel>,
    val giveaways: SectionState<GiveawayItemModel>,
    val events: SectionState<EventCardModel>,
)

/** The phone layout: header, hero, placeholder, then shelves that swipe sideways under the thumb. */
@Composable
@OptIn(ExperimentalMaterialApi::class)
private fun MobileHome(
    state: HomeState,
    banner: HomeBanner?,
    viewModel: HomeViewModel,
    links: ProjectLinks,
    modifier: Modifier,
) {
    val navigator = LocalNavigator.current
    val gutter = pageGutter()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val pullState = rememberPullRefreshState(refreshing = isRefreshing, onRefresh = viewModel::refresh)
    // A mouse wheel or trackpad overscroll has no release that ends the pull, so it would leave the indicator stuck
    // part-way down. Pull-to-refresh therefore follows the most recent pointer: it works for touch only.
    var isMousePointer by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val onGameClick = { id: Int -> navigator.navigate(GameDetailsRoute(id)) }
    val heroActions =
        remember(navigator, links) {
            HomeHeroActions(
                openDiscover = { navigator.navigate(BottomBarRoute.DiscoverRoute) },
                openGiveaways = { navigator.navigate(CompilationRoute(Compilation.Giveaways)) },
                openReleases = { navigator.navigate(BottomBarRoute.ReleasesRoute) },
                openEvents = { navigator.navigate(EventsRoute()) },
                openAbout = links.openAbout,
                openGame = { id -> navigator.navigate(GameDetailsRoute(id)) },
            )
        }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            cacheWindow = rememberLazyCacheWindow(),
            modifier =
                modifier
                    .fillMaxSize()
                    .observePointerType { isMouse -> isMousePointer = isMouse }
                    .pullRefresh(pullState, enabled = !isMousePointer),
        ) {
            item(key = "header", contentType = "header") {
                MobileHeader(onSearch = navigator::openSearch, onProfile = { navigator.navigate(ProfileRoute) })
            }
            item(key = "hero", contentType = "hero") {
                HomeIntro(
                    banner = banner,
                    actions = heroActions,
                    modifier = Modifier.pageColumn(gutter).padding(top = Dimens.space2, bottom = Dimens.space10),
                )
            }
            homeShelves(state, viewModel, gutter, onGameClick, navigator::navigate)
        }
        // The canvas, mostly opaque, so the status bar stays readable over the list scrolling under it.
        StatusBarOverlay(backgroundColor = background.copy(alpha = STATUS_BAR_SCRIM_ALPHA))
        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullState,
            modifier = Modifier.padding(top = Dimens.statusBarInsets).align(TopCenter),
        )
    }
}

/** One shelf as its own lazy item, so the list composes only the shelves near the screen. */
private fun LazyListScope.shelfItem(
    key: String,
    content: @Composable () -> Unit,
) = item(key = key, contentType = SHELF_CONTENT_TYPE) {
    Box(Modifier.padding(bottom = Dimens.space10)) { content() }
}

/**
 * The shelves in the order Home shows them. Releasing this week is left out when no game releases this week, and a
 * failed or loading shelf stays so it can be retried.
 */
@Suppress("LongMethod")
private fun LazyListScope.homeShelves(
    state: HomeState,
    viewModel: HomeViewModel,
    gutter: Dp,
    onGameClick: (Int) -> Unit,
    navigate: (NavKey) -> Unit,
) {
    val shelfModifier = Modifier.pageWidth(gutter)
    shelfItem("popular") {
        GamesShelf(
            title = stringResource(Res.string.home_screen_popular_right_now),
            state = state.trendingNow,
            cardWidth = LabelledCardWidth,
            showRank = true,
            showLabel = true,
            onRetry = viewModel::loadTrendingNow,
            seeAllRoute = CompilationRoute(Compilation.Popular),
            onSeeAll = navigate,
            onGameClick = onGameClick,
            gutter = gutter,
            modifier = shelfModifier,
        )
    }
    if (state.releasingThisWeek.showReleasingThisWeek()) {
        shelfItem("week") {
            ReleaseWeekSection(
                state = state.releasingThisWeek,
                onRetry = viewModel::loadReleasingThisWeek,
                onGameClick = onGameClick,
                onNavigate = navigate,
                gutter = gutter,
                modifier = shelfModifier,
            )
        }
    }
    shelfItem("anticipated") {
        GamesShelf(
            title = stringResource(Res.string.home_screen_popular_most_anticipated),
            state = state.mostAnticipated,
            cardWidth = TitleCardWidth,
            showRank = false,
            showLabel = false,
            onRetry = { viewModel.loadMostAnticipated() },
            seeAllRoute = CompilationRoute(Compilation.Anticipated),
            onSeeAll = navigate,
            onGameClick = onGameClick,
            gutter = gutter,
            modifier = shelfModifier,
        )
    }
    shelfItem("giveaways") {
        GiveawaysShelf(
            state = state.giveaways,
            onRetry = { viewModel.loadGiveaways() },
            onSeeAll = navigate,
            onGiveawayClick = { id -> navigate(GiveawayDetailsRoute(id)) },
            gutter = gutter,
            modifier = shelfModifier,
        )
    }
    shelfItem("events") {
        EventsCarousel(state.events, viewModel::loadEvents, navigate, Modifier.fillMaxWidth())
    }
    item(key = "end", contentType = "end") {
        LastScene(
            onExplore = { navigate(BottomBarRoute.DiscoverRoute) },
            modifier = Modifier.pageColumn(gutter).fillMaxWidth().padding(bottom = Dimens.space4),
        )
    }
}

/** The banner, then the widget. */
@Composable
private fun HomeIntro(
    banner: HomeBanner?,
    actions: HomeHeroActions,
    modifier: Modifier = Modifier,
) {
    val tablet = isLargeWindow()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Tablets and wide windows use the denser card.
        val denseWidgets = tablet || maxWidth >= WidgetRowMinWidth
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            HomeHero(banner = banner, actions = actions)
            ComingSoonCard(
                title = stringResource(Res.string.home_recommendations_title),
                description = stringResource(RecommendedShort),
                icon = Star,
                modifier = Modifier,
                maxWidth = Dp.Unspecified,
                dense = denseWidgets,
            )
        }
    }
}

/** The banner of [state], which keeps the last one while the sections load again, as during a pull to refresh. */
@Composable
private fun rememberHomeBanner(
    state: HomeState,
    giveawayTotal: Int?,
): HomeBanner? {
    // The same covers while Home stays open, others on the next visit.
    val coverSeed = rememberSaveable { Random.nextInt() }
    val lastBanner = remember { mutableStateOf<HomeBanner?>(null) }
    val banner =
        remember(state, giveawayTotal, coverSeed) {
            HomeBanner.from(
                popular = state.trendingNow,
                anticipated = state.mostAnticipated,
                week = state.releasingThisWeek,
                giveaways = state.giveaways,
                events = state.events,
                giveawayTotal = giveawayTotal,
                coverSeed = coverSeed,
            )
        }
    LaunchedEffect(banner) { if (banner != null) lastBanner.value = banner }
    return banner ?: lastBanner.value
}

/** The Home toolbar on phones and tablets. */
@Composable
private fun MobileHeader(
    onSearch: () -> Unit,
    onProfile: () -> Unit,
) {
    val gutter = pageGutter()
    Column {
        SpacerStatusBarInsets()
        Row(
            modifier =
                Modifier
                    .height(Dimens.mobileAppBarHeight)
                    .pageWidth(gutter)
                    .padding(start = gutter, end = gutter - topBarActionInset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            Image(imageVector = BraindanceMark, contentDescription = null, modifier = Modifier.size(Dimens.controlSm))
            val label = stringResource(Res.string.discover_search_placeholder)
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(Dimens.touchMin)
                        .clip(CornerShapes.pill)
                        .background(control)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onSearch)
                        .semantics { contentDescription = label }
                        .padding(horizontal = Dimens.space3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
            ) {
                Icon(
                    Search,
                    contentDescription = null,
                    tint = textMuted,
                    modifier =
                        Modifier.size(Dimens.space4 + Dimens.micro),
                )
                Text(
                    text = label,
                    style = productType.label.copy(fontWeight = FontWeight.Normal),
                    color = textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ComingSoonAction(imageVector = Bell, label = stringResource(Res.string.home_notifications_coming_soon))
                ProfileButton(onClick = onProfile)
            }
        }
    }
}

/** Free giveaways on one line that swipes sideways, under the games. */
@Suppress("LongParameterList")
@Composable
private fun GiveawaysShelf(
    state: SectionState<GiveawayItemModel>,
    onRetry: () -> Unit,
    onSeeAll: (NavKey) -> Unit,
    onGiveawayClick: (id: Int) -> Unit,
    gutter: Dp,
    modifier: Modifier = Modifier,
) {
    val cardModifier = Modifier.width(Dimens.artCardWidth)
    CarouselSection(
        title = stringResource(Res.string.home_screen_popular_latest_giveaways),
        state = state,
        modifier = modifier,
        onRetry = onRetry,
        onSeeAll = { onSeeAll(CompilationRoute(Compilation.Giveaways)) },
        horizontalPadding = gutter,
        skeleton = { GiveawayCardSkeleton(modifier = cardModifier) },
    ) { giveaways ->
        items(giveaways, key = { giveaway -> giveaway.id }, contentType = { GIVEAWAY_CARD_CONTENT_TYPE }) { giveaway ->
            GiveawayCard(item = giveaway, onClick = onGiveawayClick, modifier = cardModifier)
        }
    }
}

private const val GIVEAWAY_CARD_CONTENT_TYPE = "giveaway_card"

@Preview(widthDp = 360)
@Composable
internal fun MobileHeaderPreview() {
    BraindanceTheme {
        MobileHeader(onSearch = {}, onProfile = {})
    }
}

@Preview(widthDp = 680)
@Composable
internal fun HomeIntroPreview() {
    BraindanceTheme {
        HomeIntro(
            banner = null,
            actions = PreviewHeroActions,
            modifier = Modifier.pageColumn(pageGutter()),
        )
    }
}
