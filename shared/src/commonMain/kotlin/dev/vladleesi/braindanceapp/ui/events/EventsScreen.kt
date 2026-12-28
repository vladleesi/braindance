// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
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
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.ShareTarget
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.event_dates_range
import dev.vladleesi.braindanceapp.resources.event_empty
import dev.vladleesi.braindanceapp.resources.event_games_title
import dev.vladleesi.braindanceapp.resources.event_loading
import dev.vladleesi.braindanceapp.resources.event_unavailable
import dev.vladleesi.braindanceapp.resources.events_count
import dev.vladleesi.braindanceapp.resources.events_live_and_upcoming
import dev.vladleesi.braindanceapp.resources.events_loading
import dev.vladleesi.braindanceapp.resources.events_none_live_or_upcoming
import dev.vladleesi.braindanceapp.resources.events_past
import dev.vladleesi.braindanceapp.resources.home_events_title
import dev.vladleesi.braindanceapp.resources.release_week_games
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.components.CardGrid
import dev.vladleesi.braindanceapp.ui.components.CountHeading
import dev.vladleesi.braindanceapp.ui.components.GameCard
import dev.vladleesi.braindanceapp.ui.components.GameCardSkeleton
import dev.vladleesi.braindanceapp.ui.components.HeroTopAppBar
import dev.vladleesi.braindanceapp.ui.components.LOADING_ROWS
import dev.vladleesi.braindanceapp.ui.components.PageAbove
import dev.vladleesi.braindanceapp.ui.components.PageHead
import dev.vladleesi.braindanceapp.ui.components.PagedGridCardWidth
import dev.vladleesi.braindanceapp.ui.components.SectionEmpty
import dev.vladleesi.braindanceapp.ui.components.SectionError
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.StatusBarOverlay
import dev.vladleesi.braindanceapp.ui.components.TextLineSkeleton
import dev.vladleesi.braindanceapp.ui.components.TopAppBar
import dev.vladleesi.braindanceapp.ui.components.TopBarLayout
import dev.vladleesi.braindanceapp.ui.components.bleedPast
import dev.vladleesi.braindanceapp.ui.components.pageContentWidth
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.pageSidePadding
import dev.vladleesi.braindanceapp.ui.components.rememberTabAbove
import dev.vladleesi.braindanceapp.ui.components.userMessage
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.navBar
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.secondaryText
import dev.vladleesi.braindanceapp.utils.openExternalUrl
import dev.vladleesi.braindanceapp.utils.rememberLazyCacheWindow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val HEADER_KEY = "event-header"
private const val SECTION_TITLE_KEY = "event-games-title"
private const val MESSAGE_KEY = "event-games-message"
private const val SKELETON_SECTION_TITLE_FRACTION = 0.25f

@Composable
internal fun EventsScreen(
    route: EventsRoute,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalNavigator.current
    val viewModel: EventsViewModel = koinViewModel(parameters = { parametersOf(route) })
    LaunchedEffect(viewModel) { viewModel.load() }

    if (route.id == null) {
        val events by viewModel.events.collectAsStateWithLifecycle()
        val grid = rememberLazyGridState()
        TopBarLayout(
            bar = {
                Column {
                    SpacerStatusBarInsets()
                    TopAppBar(
                        title = stringResource(Res.string.home_events_title),
                        titleStyle = productType.h2Mobile,
                        showBackButton = true,
                        onBackButtonPressed = { navigator.goBack() },
                    )
                }
            },
            modifier = modifier,
        ) {
            EventsList(
                state = events,
                onRetry = viewModel::refresh,
                onOpenEvent = { navigator.navigate(EventsRoute(it)) },
                grid = grid,
                above = rememberTabAbove(),
            )
        }
    } else {
        val detail by viewModel.detail.collectAsStateWithLifecycle()
        val uriHandler = LocalUriHandler.current
        EventDetails(
            detail = detail,
            onRetry = viewModel::refresh,
            onWatch = { uriHandler.openExternalUrl(it) },
            onOpenGame = { navigator.navigate(GameDetailsRoute(it)) },
            onBack = { navigator.goBack() },
            modifier = modifier,
        )
    }
}

@Composable
private fun EventsList(
    state: SectionState<EventCardModel>,
    onRetry: () -> Unit,
    onOpenEvent: (Int) -> Unit,
    grid: LazyGridState,
    above: PageAbove? = null,
) {
    val gutter = pageGutter()
    val loading = state == SectionState.Loading
    val loadingSemantics =
        if (loading) {
            val label = stringResource(Res.string.events_loading)
            Modifier.semantics {
                contentDescription = label
                liveRegion = LiveRegionMode.Polite
            }
        } else {
            Modifier
        }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val spacing = Dimens.space4
        val pageWidth = pageContentWidth(maxWidth, gutter)
        val sidePadding = pageSidePadding(maxWidth, gutter)
        val columns = ((pageWidth + spacing) / (EventCardMinWidth + spacing)).toInt().coerceAtLeast(1)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize().then(loadingSemantics),
            state = grid,
            contentPadding =
                PaddingValues(
                    start = sidePadding,
                    top = Dimens.space1,
                    end = sidePadding,
                    bottom = Dimens.space4,
                ),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(EventRowGap),
            userScrollEnabled = !loading,
        ) {
            if (above != null) {
                item(key = "page-head", span = { GridItemSpan(maxLineSpan) }, contentType = "page-head") {
                    PageHead(above = above)
                }
            }
            when (state) {
                SectionState.Loading ->
                    items(columns * LOADING_ROWS, key = { "event-skeleton-$it" }, contentType = { "event-skeleton" }) {
                        EventCardSkeleton()
                    }
                is SectionState.Error ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SectionError(state.error.userMessage(), onRetry)
                    }
                is SectionState.Success -> {
                    val (past, current) = state.items.partition { it.status == EventStatus.ENDED }
                    if (state.items.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) { SectionEmpty() }
                    } else {
                        eventSection(Res.string.events_live_and_upcoming, current, onOpenEvent)
                        if (current.isEmpty()) {
                            item(key = "no-current", span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = stringResource(Res.string.events_none_live_or_upcoming),
                                    style = MaterialTheme.typography.caption,
                                )
                            }
                        }
                        if (past.isNotEmpty()) eventSection(Res.string.events_past, past, onOpenEvent)
                    }
                }
            }
        }
    }
}

/** A heading with its count over the whole width, then the [events] in the API's order. */
private fun LazyGridScope.eventSection(
    title: StringResource,
    events: List<EventCardModel>,
    onOpenEvent: (Int) -> Unit,
) {
    item(key = title.key, span = { GridItemSpan(maxLineSpan) }, contentType = "section-title") {
        CountHeading(
            title = stringResource(title),
            count = events.size,
            spokenCount = pluralStringResource(Res.plurals.events_count, events.size, events.size),
            // The gap to the cards is 12 dp, less than the one between rows.
            modifier = Modifier.padding(top = Dimens.space1).layoutGapBelow(HeadingToCards - EventRowGap),
        )
    }
    items(events, key = { it.id }, contentType = { "event" }) { event -> EventCard(event, { onOpenEvent(event.id) }) }
}

/** Changes the space under this element by [change], which may be negative, without moving the element. */
private fun Modifier.layoutGapBelow(change: Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height + change.roundToPx()) { placeable.place(0, 0) }
    }

private val EventCardMinWidth = 272.dp
private val EventRowGap = 28.dp
private val HeadingToCards = 12.dp
private val GamesTitleTopPadding = Dimens.space8

@Composable
@Suppress("LongParameterList")
private fun EventDetails(
    detail: EventDetail,
    onRetry: () -> Unit,
    onWatch: (String) -> Unit,
    onOpenGame: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val event =
        when (detail) {
            is EventDetail.Ready -> detail.event
            is EventDetail.Error -> detail.event
            else -> null
        }
    val grid = rememberLazyGridState()
    val loading = detail == EventDetail.Loading
    BoxWithConstraints(modifier.fillMaxSize()) {
        // The hero spans the whole width while the grid insets its cards by the page margins, so it steps out of them.
        val sidePadding = pageSidePadding(maxWidth, pageGutter())
        if (loading) {
            EventDetailsSkeleton(sidePadding)
        } else {
            val topInset = Dimens.backTopBarHeightWithInsets
            CardGrid(
                modifier = Modifier,
                cardWidth = PagedGridCardWidth.Games,
                state = grid,
                cacheWindow = rememberLazyCacheWindow(),
                // The hero starts under the top bar; without an event there is no hero, so the content starts below it.
                topPadding = if (event != null) 0.dp else topInset,
            ) {
                if (event != null) {
                    item(key = HEADER_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = HEADER_KEY) {
                        EventHero(event, onWatch, Modifier.bleedPast(sidePadding))
                    }
                }
                when (detail) {
                    EventDetail.Loading -> Unit
                    EventDetail.Unavailable ->
                        item(key = MESSAGE_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = "unavailable") {
                            Text(stringResource(Res.string.event_unavailable), color = secondaryText)
                        }
                    is EventDetail.Error ->
                        item(key = MESSAGE_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = "error") {
                            SectionError(detail.error.userMessage(), onRetry)
                        }
                    is EventDetail.Ready -> {
                        item(
                            key = SECTION_TITLE_KEY,
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = SECTION_TITLE_KEY,
                        ) {
                            GamesTitle(
                                count = detail.games.size,
                                modifier = Modifier.padding(top = if (event != null) GamesTitleTopPadding else 0.dp),
                            )
                        }
                        if (detail.games.isEmpty()) {
                            item(key = MESSAGE_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                                if (event?.status == EventStatus.UPCOMING) {
                                    Text(stringResource(Res.string.event_empty), color = secondaryText)
                                } else {
                                    SectionEmpty()
                                }
                            }
                        }
                        items(detail.games, key = { it.id }, contentType = { "game" }) {
                            GameCard(it, onOpenGame, showTitle = true, titleLines = 2)
                        }
                    }
                }
            }
        }
        EventDetailsTopBar(event, grid, loading = loading, onBack = onBack)
    }
}

/** "Featured games" with how many there are, quieter, beside it. */
@Composable
private fun GamesTitle(
    count: Int,
    modifier: Modifier = Modifier,
) {
    CountHeading(
        title = stringResource(Res.string.event_games_title),
        count = count,
        spokenCount = pluralStringResource(Res.plurals.release_week_games, count, count),
        modifier = modifier,
    )
}

/**
 * The top bar: the back and share controls over the Ink hero, with the event's name and dates appearing as the page
 * scrolls under it. While the event loads it has the back button alone. A page with no event to show has a plain bar.
 */
@Composable
private fun EventDetailsTopBar(
    event: EventCardModel?,
    grid: LazyGridState,
    loading: Boolean,
    onBack: () -> Unit,
) {
    when {
        loading -> HeroTopAppBar(title = "", shareTarget = null, onBack = onBack, scrolledPx = { 0 })
        event != null ->
            HeroTopAppBar(
                title = event.name,
                shareTarget = ShareTarget.Event(event.id, event.name),
                onBack = onBack,
                // The hero is the first item, so its scroll offset is how far it has moved.
                scrolledPx = {
                    if (grid.firstVisibleItemIndex == 0) grid.firstVisibleItemScrollOffset else Int.MAX_VALUE
                },
                subtitle = eventDates(event.startDate, event.endDate),
                titleStyle = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.SemiBold),
            )
        else ->
            Column {
                StatusBarOverlay(backgroundColor = navBar)
                TopAppBar(
                    tabBarColor = navBar,
                    title = stringResource(Res.string.home_events_title),
                    titleColor = foreground,
                    titleStyle = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.SemiBold),
                    showBackButton = true,
                    onBackButtonPressed = onBack,
                )
            }
    }
}

@Composable
private fun EventDetailsSkeleton(sidePadding: Dp) {
    val loadingLabel = stringResource(Res.string.event_loading)
    CardGrid(
        modifier =
            Modifier.semantics {
                contentDescription = loadingLabel
                liveRegion = LiveRegionMode.Polite
            },
        cardWidth = PagedGridCardWidth.Games,
        userScrollEnabled = false,
        topPadding = 0.dp,
    ) { columns ->
        item(key = HEADER_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = "header-skeleton") {
            EventHeroSkeleton(Modifier.bleedPast(sidePadding))
        }
        item(key = SECTION_TITLE_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = "title-skeleton") {
            TextLineSkeleton(
                MaterialTheme.typography.h3,
                widthFraction = SKELETON_SECTION_TITLE_FRACTION,
                modifier = Modifier.padding(top = GamesTitleTopPadding),
            )
        }
        items(columns * LOADING_ROWS, key = { "game-skeleton-$it" }, contentType = { "game-skeleton" }) {
            GameCardSkeleton(showTitle = true, titleLines = 2)
        }
    }
}

@Composable
private fun eventDates(
    start: String,
    end: String?,
): String = end?.let { stringResource(Res.string.event_dates_range, start, it) } ?: start

@Preview
@Composable
internal fun EventsListPreview() {
    BraindanceTheme {
        EventsList(SectionState.Success(listOf(PreviewEvent)), {}, {}, grid = rememberLazyGridState())
    }
}

@Preview
@Composable
internal fun EventsListLoadingPreview() {
    BraindanceTheme {
        EventsList(SectionState.Loading, {}, {}, grid = rememberLazyGridState())
    }
}

@Preview
@Composable
internal fun EventDetailsPreview() {
    BraindanceTheme {
        EventDetails(EventDetail.Ready(PreviewEvent, listOf(GameCardModel(1, "Sample Game", ""))), {}, {}, {}, {})
    }
}

@Preview
@Composable
internal fun EventDetailsTopBarPreview() {
    BraindanceTheme {
        EventDetailsTopBar(PreviewEvent, rememberLazyGridState(), loading = false, onBack = {})
    }
}

@Preview
@Composable
internal fun EventDetailsSkeletonPreview() {
    BraindanceTheme { EventDetailsSkeleton(sidePadding = 0.dp) }
}
