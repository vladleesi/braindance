// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import Bell
import CalendarDays
import Search
import Star
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.TopCenter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routeLink
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.discover_search_placeholder
import dev.vladleesi.braindanceapp.resources.home_events_title
import dev.vladleesi.braindanceapp.resources.home_notifications_coming_soon
import dev.vladleesi.braindanceapp.resources.home_recommendations_description
import dev.vladleesi.braindanceapp.resources.home_recommendations_short
import dev.vladleesi.braindanceapp.resources.home_recommendations_title
import dev.vladleesi.braindanceapp.resources.home_screen_popular_latest_giveaways
import dev.vladleesi.braindanceapp.resources.home_screen_popular_most_anticipated
import dev.vladleesi.braindanceapp.resources.home_screen_popular_right_now
import dev.vladleesi.braindanceapp.resources.home_upcoming_releases_description
import dev.vladleesi.braindanceapp.resources.home_upcoming_releases_short
import dev.vladleesi.braindanceapp.resources.releases_upcoming_title
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.system.isLargeWindow
import dev.vladleesi.braindanceapp.ui.components.CarouselSection
import dev.vladleesi.braindanceapp.ui.components.ComingSoonAction
import dev.vladleesi.braindanceapp.ui.components.ComingSoonCard
import dev.vladleesi.braindanceapp.ui.components.PageScrollbar
import dev.vladleesi.braindanceapp.ui.components.ProfileButton
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.StatusBarOverlay
import dev.vladleesi.braindanceapp.ui.components.SupportingPaneWidth
import dev.vladleesi.braindanceapp.ui.components.desktop.DesktopCardRow
import dev.vladleesi.braindanceapp.ui.components.desktop.DesktopGridColumns
import dev.vladleesi.braindanceapp.ui.components.desktop.DesktopSection
import dev.vladleesi.braindanceapp.ui.components.giveaways.GiveawayCard
import dev.vladleesi.braindanceapp.ui.components.giveaways.GiveawayCardSkeleton
import dev.vladleesi.braindanceapp.ui.components.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.ui.components.home.EventCard
import dev.vladleesi.braindanceapp.ui.components.home.EventCardSkeleton
import dev.vladleesi.braindanceapp.ui.components.home.EventsCarousel
import dev.vladleesi.braindanceapp.ui.components.home.GameCard
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardSkeleton
import dev.vladleesi.braindanceapp.ui.components.home.HomeHero
import dev.vladleesi.braindanceapp.ui.components.home.HomeHeroLargeArtworkMinWidth
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageContentWidth
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.pageWidth
import dev.vladleesi.braindanceapp.ui.components.topBarActionInset
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.icons.BraindanceMark
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.EventCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.HomeViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.SectionState
import dev.vladleesi.braindanceapp.utils.observePointerType
import dev.vladleesi.braindanceapp.utils.rememberLazyCacheWindow
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val STATUS_BAR_SCRIM_ALPHA = 0.8f
private const val GAME_CARD_CONTENT_TYPE = "game_card"

private val PopularWidthMobile = 140.dp
private val AnticipatedWidthMobile = 118.dp
private val UpcomingShort = Res.string.home_upcoming_releases_short
private val UpcomingFull = Res.string.home_upcoming_releases_description
private val RecommendedShort = Res.string.home_recommendations_short
private val RecommendedFull = Res.string.home_recommendations_description
private val WidgetRowMinWidth = SupportingPaneWidth * 2 + Dimens.space4

/**
 * Home: an Ink hero, two placeholders for planned features, and two shelves of games. Wide Web windows and phones use
 * the same state and shelves; only the hero, the placeholders, and the card sizes change.
 */
@Composable
fun HomeScreen(
    modifier: Modifier,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val trendingNow by viewModel.trendingNow.collectAsStateWithLifecycle()
    val mostAnticipated by viewModel.mostAnticipated.collectAsStateWithLifecycle()
    val giveaways by viewModel.giveaways.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()

    // Loads only on first navigation; switching layouts does not reload.
    LaunchedEffect(Unit) { viewModel.load() }
    // A section that failed while the app was away would otherwise stay failed until its Retry or a cold start.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.appStopped() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.appResumed() }

    val state = HomeState(trendingNow, mostAnticipated, giveaways, events)
    if (desktopLayout() != null) {
        DesktopHome(state, viewModel, modifier)
    } else {
        MobileHome(state, viewModel, modifier)
    }
}

/** What Home shows, read from the [HomeViewModel]'s sections. */
private class HomeState(
    val trendingNow: SectionState<GameCardModel>,
    val mostAnticipated: SectionState<GameCardModel>,
    val giveaways: SectionState<GiveawayItemModel>,
    val events: SectionState<EventCardModel>,
)

@Composable
private fun DesktopHome(
    state: HomeState,
    viewModel: HomeViewModel,
    modifier: Modifier,
) {
    val navigator = LocalNavigator.current
    val gutter = pageGutter()
    val scrollState = rememberScrollState()
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = modifier.fillMaxSize().verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(Dimens.space12),
        ) {
            // The page column holds the hero row and the shelves, which are fixed rows that never scroll.
            HomeIntro(
                trending = state.trendingNow,
                onExplore = { navigator.navigate(BottomBarRoute.DiscoverRoute) },
                onGiveaways = { navigator.navigate(CompilationRoute(Compilation.Giveaways)) },
                modifier = Modifier.pageColumn(gutter).padding(top = Dimens.space6),
            )
            DesktopShelves(
                trendingNow = state.trendingNow,
                mostAnticipated = state.mostAnticipated,
                giveaways = state.giveaways,
                events = state.events,
                viewModel = viewModel,
                gutter = gutter,
            )
            Box(Modifier.height(Dimens.space18 - Dimens.space12))
        }
        PageScrollbar(scrollState)
    }
}

/** The phone layout: header, hero, placeholders, then shelves that swipe sideways under the thumb. */
@Composable
@OptIn(ExperimentalMaterialApi::class)
private fun MobileHome(
    state: HomeState,
    viewModel: HomeViewModel,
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
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            cacheWindow = rememberLazyCacheWindow(),
            modifier =
                modifier
                    .fillMaxSize()
                    .observePointerType { isMouse -> isMousePointer = isMouse }
                    .pullRefresh(pullState, enabled = !isMousePointer),
            contentPadding = PaddingValues(bottom = Dimens.space10),
        ) {
            item(contentType = "header") {
                MobileHeader(onSearch = navigator::openSearch, onProfile = { navigator.navigate(ProfileRoute) })
            }
            item(contentType = "hero") {
                HomeIntro(
                    trending = state.trendingNow,
                    onExplore = { navigator.navigate(BottomBarRoute.DiscoverRoute) },
                    onGiveaways = { navigator.navigate(CompilationRoute(Compilation.Giveaways)) },
                    modifier = Modifier.pageColumn(gutter).padding(top = Dimens.space2, bottom = Dimens.space10),
                )
            }
            item(contentType = "shelf") {
                MobileShelves(state, viewModel, gutter, onGameClick)
            }
        }
        PageScrollbar(listState)
        // The canvas, mostly opaque, so the status bar stays readable over the list scrolling under it.
        StatusBarOverlay(backgroundColor = background.copy(alpha = STATUS_BAR_SCRIM_ALPHA))
        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullState,
            modifier = Modifier.padding(top = Dimens.statusBarInsets).align(TopCenter),
        )
    }
}

@Composable
private fun MobileShelves(
    state: HomeState,
    viewModel: HomeViewModel,
    gutter: Dp,
    onGameClick: (Int) -> Unit,
) {
    val navigator = LocalNavigator.current
    val shelfModifier = Modifier.pageWidth(gutter)
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space10)) {
        GamesShelf(
            title = stringResource(Res.string.home_screen_popular_right_now),
            state = state.trendingNow,
            cardWidth = PopularWidthMobile,
            ranked = true,
            onRetry = viewModel::loadTrendingNow,
            seeAllRoute = CompilationRoute(Compilation.Popular),
            onSeeAll = navigator::navigate,
            onGameClick = onGameClick,
            gutter = gutter,
            modifier = shelfModifier,
        )
        GamesShelf(
            title = stringResource(Res.string.home_screen_popular_most_anticipated),
            state = state.mostAnticipated,
            cardWidth = AnticipatedWidthMobile,
            ranked = false,
            onRetry = { viewModel.loadMostAnticipated() },
            seeAllRoute = CompilationRoute(Compilation.Anticipated),
            onSeeAll = navigator::navigate,
            onGameClick = onGameClick,
            gutter = gutter,
            modifier = shelfModifier,
        )
        GiveawaysShelf(
            state = state.giveaways,
            onRetry = { viewModel.loadGiveaways() },
            onSeeAll = navigator::navigate,
            onGiveawayClick = { id -> navigator.navigate(GiveawayDetailsRoute(id)) },
            gutter = gutter,
            modifier = shelfModifier,
        )
        EventsCarousel(state.events, viewModel::loadEvents, navigator::navigate, Modifier.fillMaxWidth())
    }
}

/**
 * The desktop sections: one fixed row of as many cards as fit the page column, so the page needs no sideways scrolling
 * and no arrow buttons. A wider window shows more cards instead of larger ones.
 */
@Suppress("LongParameterList")
@Composable
private fun DesktopShelves(
    trendingNow: SectionState<GameCardModel>,
    mostAnticipated: SectionState<GameCardModel>,
    giveaways: SectionState<GiveawayItemModel>,
    events: SectionState<EventCardModel>,
    viewModel: HomeViewModel,
    gutter: Dp,
) {
    val navigator = LocalNavigator.current
    val onGameClick = { id: Int -> navigator.navigate(GameDetailsRoute(id)) }
    BoxWithConstraints(Modifier.pageWidth(gutter)) {
        val columns = remember(maxWidth, gutter) { DesktopGridColumns.forWidth(pageContentWidth(maxWidth, gutter)) }
        Column(
            modifier = Modifier.padding(horizontal = gutter),
            verticalArrangement = Arrangement.spacedBy(Dimens.space12),
        ) {
            DesktopSection(
                title = stringResource(Res.string.home_screen_popular_right_now),
                onSeeAll = { navigator.navigate(CompilationRoute(Compilation.Popular)) },
                seeAllRoute = CompilationRoute(Compilation.Popular),
            ) {
                DesktopCardRow(
                    state = trendingNow,
                    columns = columns.games,
                    onRetry = viewModel::loadTrendingNow,
                    skeleton = { GameCardSkeleton(showTitle = true, modifier = it) },
                ) { card, itemModifier ->
                    val rank = (trendingNow as? SectionState.Success)?.items?.indexOf(card)?.plus(1)
                    GameCard(card = card, onClick = onGameClick, showTitle = true, rank = rank, modifier = itemModifier)
                }
            }
            DesktopSection(
                title = stringResource(Res.string.home_screen_popular_most_anticipated),
                onSeeAll = { navigator.navigate(CompilationRoute(Compilation.Anticipated)) },
                seeAllRoute = CompilationRoute(Compilation.Anticipated),
            ) {
                DesktopCardRow(
                    state = mostAnticipated,
                    columns = columns.anticipated,
                    onRetry = { viewModel.loadMostAnticipated() },
                    skeleton = { GameCardSkeleton(showTitle = true, showLabel = false, modifier = it) },
                ) { card, itemModifier ->
                    GameCard(
                        card = card,
                        onClick = onGameClick,
                        showTitle = true,
                        showLabel = false,
                        modifier = itemModifier,
                    )
                }
            }
            DesktopSection(
                title = stringResource(Res.string.home_screen_popular_latest_giveaways),
                onSeeAll = { navigator.navigate(CompilationRoute(Compilation.Giveaways)) },
                seeAllRoute = CompilationRoute(Compilation.Giveaways),
            ) {
                DesktopCardRow(
                    state = giveaways,
                    columns = columns.giveaways,
                    onRetry = { viewModel.loadGiveaways() },
                    skeleton = { GiveawayCardSkeleton(modifier = it) },
                ) { item, itemModifier ->
                    GiveawayCard(
                        item = item,
                        onClick = { id -> navigator.navigate(GiveawayDetailsRoute(id)) },
                        modifier = itemModifier,
                    )
                }
            }
            DesktopSection(
                title = stringResource(Res.string.home_events_title),
                onSeeAll = { navigator.navigate(EventsRoute()) },
                seeAllRoute = EventsRoute(),
            ) {
                DesktopCardRow(
                    state = events,
                    columns = columns.giveaways,
                    onRetry = viewModel::loadEvents,
                    skeleton = { EventCardSkeleton(it) },
                ) { event, itemModifier ->
                    EventCard(event, { navigator.navigate(EventsRoute(event.id)) }, itemModifier)
                }
            }
        }
    }
}

/** The banner and widgets share a row only when each has room for its text and artwork. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeIntro(
    trending: SectionState<GameCardModel>,
    onExplore: () -> Unit,
    onGiveaways: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val desktop = desktopLayout() != null
    val tablet = !desktop && isLargeWindow()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val useSideColumn = desktop && maxWidth >= HomeHeroLargeArtworkMinWidth + SupportingPaneWidth + Dimens.space6
        val widgetsFitInRow = maxWidth >= WidgetRowMinWidth
        val denseWidgets = tablet || (!useSideColumn && widgetsFitInRow)
        val useFullDescriptions = desktop && !denseWidgets
        val banner: @Composable () -> Unit = {
            HomeHero(
                covers = (trending as? SectionState.Success)?.items.orEmpty(),
                coversLoading = trending == SectionState.Loading,
                onExploreClick = onExplore,
                onGiveawaysClick = onGiveaways,
                exploreRoute = BottomBarRoute.DiscoverRoute,
                giveawaysRoute = CompilationRoute(Compilation.Giveaways),
            )
        }
        val widgets: List<@Composable (modifier: Modifier) -> Unit> =
            listOf(
                { cardModifier ->
                    ComingSoonCard(
                        title = stringResource(Res.string.releases_upcoming_title),
                        description = stringResource(if (useFullDescriptions) UpcomingFull else UpcomingShort),
                        icon = CalendarDays,
                        modifier = cardModifier,
                        maxWidth = Dp.Unspecified,
                        dense = denseWidgets,
                    )
                },
                { cardModifier ->
                    ComingSoonCard(
                        title = stringResource(Res.string.home_recommendations_title),
                        description = stringResource(if (useFullDescriptions) RecommendedFull else RecommendedShort),
                        icon = Star,
                        modifier = cardModifier,
                        maxWidth = Dp.Unspecified,
                        dense = denseWidgets,
                    )
                },
            )
        if (useSideColumn) {
            DesktopHeroRow(banner = banner) {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                    widgets.forEach { widget -> widget(Modifier) }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                banner()
                if (widgetsFitInRow) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                        widgets.forEach { widget -> widget(Modifier.weight(1f).fillMaxRowHeight()) }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                        widgets.forEach { widget -> widget(Modifier) }
                    }
                }
            }
        }
    }
}

/** Size the widget column to its text and give the banner at least that much height. */
@Composable
private fun DesktopHeroRow(
    banner: @Composable () -> Unit,
    widgets: @Composable () -> Unit,
) {
    Layout(contents = listOf(banner, widgets)) { (hero, sections), constraints ->
        val gap = Dimens.space6.roundToPx()
        val sectionsWidth = SupportingPaneWidth.roundToPx()
        val width = constraints.maxWidth
        val heroWidth = width - sectionsWidth - gap
        val sectionsPlaceable = sections.single().measure(Constraints.fixedWidth(sectionsWidth))
        val heroPlaceable =
            hero.single().measure(
                Constraints(minWidth = heroWidth, maxWidth = heroWidth, minHeight = sectionsPlaceable.height),
            )
        layout(width, heroPlaceable.height) {
            heroPlaceable.placeRelative(0, 0)
            sectionsPlaceable.placeRelative(heroWidth + gap, (heroPlaceable.height - sectionsPlaceable.height) / 2)
        }
    }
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
                        .routeLink(BottomBarRoute.DiscoverRoute)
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
                        Modifier.size(
                            Dimens.space4 + Dimens.micro,
                        ),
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

/**
 * One line of covers that scrolls sideways: it never wraps. [ranked] numbers the covers and shows each game's reason;
 * without it the shelf shows titles only.
 */
@Suppress("LongParameterList")
@Composable
private fun GamesShelf(
    title: String,
    state: SectionState<GameCardModel>,
    cardWidth: Dp,
    ranked: Boolean,
    onRetry: () -> Unit,
    seeAllRoute: NavKey,
    onSeeAll: (NavKey) -> Unit,
    onGameClick: (id: Int) -> Unit,
    gutter: Dp,
    modifier: Modifier = Modifier,
) {
    val cardModifier = Modifier.width(cardWidth)
    CarouselSection(
        title = title,
        state = state,
        modifier = modifier,
        onRetry = onRetry,
        onSeeAll = { onSeeAll(seeAllRoute) },
        seeAllRoute = seeAllRoute,
        horizontalPadding = gutter,
        skeleton = { GameCardSkeleton(showTitle = true, showLabel = ranked, modifier = cardModifier) },
    ) { games ->
        itemsIndexed(games, key = {
            _,
            game,
            ->
            game.id
        }, contentType = { _, _ -> GAME_CARD_CONTENT_TYPE }) { index, game ->
            GameCard(
                card = game,
                onClick = onGameClick,
                showTitle = true,
                showLabel = ranked,
                rank = if (ranked) index + 1 else null,
                modifier = cardModifier,
            )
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
    val cardModifier = Modifier.width(Dimens.giveAwayCardWidth)
    CarouselSection(
        title = stringResource(Res.string.home_screen_popular_latest_giveaways),
        state = state,
        modifier = modifier,
        onRetry = onRetry,
        onSeeAll = { onSeeAll(CompilationRoute(Compilation.Giveaways)) },
        seeAllRoute = CompilationRoute(Compilation.Giveaways),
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
            trending = SectionState.Loading,
            onExplore = {},
            onGiveaways = {},
            modifier = Modifier.pageColumn(pageGutter()),
        )
    }
}
