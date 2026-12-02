// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.PageTitle
import dev.vladleesi.braindanceapp.navigation.ShareTarget
import dev.vladleesi.braindanceapp.navigation.externalLink
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.event_dates_range
import dev.vladleesi.braindanceapp.resources.event_empty
import dev.vladleesi.braindanceapp.resources.event_games_title
import dev.vladleesi.braindanceapp.resources.event_loading
import dev.vladleesi.braindanceapp.resources.event_unavailable
import dev.vladleesi.braindanceapp.resources.event_watch
import dev.vladleesi.braindanceapp.resources.events_loading
import dev.vladleesi.braindanceapp.resources.home_events_title
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.ui.components.CardGrid
import dev.vladleesi.braindanceapp.ui.components.LOADING_ROWS
import dev.vladleesi.braindanceapp.ui.components.PageScrollbar
import dev.vladleesi.braindanceapp.ui.components.PagedGridCardWidth
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.ScrollAwayBarLayout
import dev.vladleesi.braindanceapp.ui.components.SectionEmpty
import dev.vladleesi.braindanceapp.ui.components.SectionError
import dev.vladleesi.braindanceapp.ui.components.ShareButton
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.StatusBarOverlay
import dev.vladleesi.braindanceapp.ui.components.TextLineSkeleton
import dev.vladleesi.braindanceapp.ui.components.TopAppBar
import dev.vladleesi.braindanceapp.ui.components.home.EventCard
import dev.vladleesi.braindanceapp.ui.components.home.EventCardSkeleton
import dev.vladleesi.braindanceapp.ui.components.home.EventLogo
import dev.vladleesi.braindanceapp.ui.components.home.EventLogoSkeleton
import dev.vladleesi.braindanceapp.ui.components.home.EventStatusTag
import dev.vladleesi.braindanceapp.ui.components.home.GameCard
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardSkeleton
import dev.vladleesi.braindanceapp.ui.components.home.PreviewEvent
import dev.vladleesi.braindanceapp.ui.components.pageContentWidth
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.pageSidePadding
import dev.vladleesi.braindanceapp.ui.components.rememberContentScrollPosition
import dev.vladleesi.braindanceapp.ui.components.showsShareActions
import dev.vladleesi.braindanceapp.ui.components.userMessage
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.ArrowUpRight
import dev.vladleesi.braindanceapp.ui.style.navBar
import dev.vladleesi.braindanceapp.ui.style.secondaryText
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.viewmodels.EventCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventDetail
import dev.vladleesi.braindanceapp.ui.viewmodels.EventStatus
import dev.vladleesi.braindanceapp.ui.viewmodels.EventsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.SectionState
import dev.vladleesi.braindanceapp.utils.calculateScrollTopBarColors
import dev.vladleesi.braindanceapp.utils.formatEventDate
import dev.vladleesi.braindanceapp.utils.openExternalUrl
import dev.vladleesi.braindanceapp.utils.placeholder
import dev.vladleesi.braindanceapp.utils.rememberCachedLazyGridState
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Instant

private const val HEADER_KEY = "event-header"
private const val SECTION_TITLE_KEY = "event-games-title"
private const val MESSAGE_KEY = "event-games-message"
private const val SKELETON_STATUS_FRACTION = 0.23f
private const val SKELETON_NAME_FRACTION = 0.76f
private const val SKELETON_SECTION_TITLE_FRACTION = 0.25f
private val SkeletonSampleDate = Instant.parse("2026-11-21T20:20:00Z")

@Composable
internal fun EventsScreen(
    route: EventsRoute,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalNavigator.current
    val viewModel: EventsViewModel = koinViewModel(parameters = { parametersOf(route) })
    LaunchedEffect(viewModel) { viewModel.load() }

    if (route.id == null) {
        PageTitle(route, stringResource(Res.string.home_events_title))
        val events by viewModel.events.collectAsStateWithLifecycle()
        val grid = rememberLazyGridState()
        ScrollAwayBarLayout(
            position = rememberContentScrollPosition(grid),
            bar = {
                Column {
                    SpacerStatusBarInsets()
                    TopAppBar(
                        title = stringResource(Res.string.home_events_title),
                        titleStyle = MaterialTheme.typography.h2,
                        showBackButton = true,
                        onBackButtonPressed = { navigator.goBack() },
                    )
                }
            },
            modifier = modifier,
            barHeight = Dimens.backTopBarHeight,
        ) { topInset ->
            EventsList(
                state = events,
                onRetry = viewModel::refresh,
                onOpenEvent = { navigator.navigate(EventsRoute(it)) },
                grid = grid,
                topInset = topInset,
            )
        }
    } else {
        val detail by viewModel.detail.collectAsStateWithLifecycle()
        PageTitle(route, (detail as? EventDetail.Ready)?.event?.name ?: (detail as? EventDetail.Error)?.event?.name)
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
    topInset: Dp,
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
        val columns = ((pageWidth + spacing) / (Dimens.giveAwayCardWidth + spacing)).toInt().coerceAtLeast(1)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize().then(loadingSemantics),
            state = grid,
            contentPadding =
                PaddingValues(
                    start = sidePadding,
                    top = topInset + Dimens.space4,
                    end = sidePadding,
                    bottom = Dimens.space4,
                ),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(spacing),
            userScrollEnabled = !loading,
        ) {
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
                    if (state.items.isEmpty()) item { SectionEmpty() }
                    items(state.items, key = { it.id }, contentType = { "event" }) { event ->
                        EventCard(event, { onOpenEvent(event.id) })
                    }
                }
            }
        }
        if (!loading) PageScrollbar(grid)
    }
}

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
    val grid = rememberCachedLazyGridState()
    Box(modifier.fillMaxSize()) {
        if (detail == EventDetail.Loading) {
            EventDetailsSkeleton()
        } else {
            val topInset = Dimens.backTopBarHeightWithInsets
            CardGrid(
                modifier = Modifier,
                cardWidth = PagedGridCardWidth.Games,
                state = grid,
                topPadding = topInset,
                scrollbarTopInset = topInset,
            ) {
                if (event != null) {
                    item(key = HEADER_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = HEADER_KEY) {
                        EventHeader(event, onWatch)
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
                            Text(
                                stringResource(Res.string.event_games_title),
                                style = MaterialTheme.typography.h3,
                                modifier = Modifier.semantics { heading() },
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
        EventDetailsTopBar(event, grid, loading = detail == EventDetail.Loading, onBack = onBack)
    }
}

@Composable
private fun EventDetailsTopBar(
    event: EventCardModel?,
    grid: LazyGridState,
    loading: Boolean,
    onBack: () -> Unit,
) {
    val (barColor, chipColor, titleColor) =
        when {
            loading -> Triple(Color.Transparent, navBar, Color.Transparent)
            event == null -> Triple(navBar, Color.Transparent, foreground)
            else -> grid.calculateScrollTopBarColors()
        }
    val title =
        when {
            titleColor.alpha == 0f -> ""
            event != null -> event.name
            else -> stringResource(Res.string.home_events_title)
        }
    Column {
        StatusBarOverlay(backgroundColor = barColor)
        TopAppBar(
            tabBarColor = barColor,
            title = title,
            subtitle = event?.let { eventDates(it.startDate, it.endDate) }.orEmpty(),
            titleColor = titleColor,
            titleStyle = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.SemiBold),
            showBackButton = true,
            backButtonBackgroundColor = chipColor,
            onBackButtonPressed = onBack,
            actions =
                if (event != null && showsShareActions()) {
                    { ShareButton(ShareTarget.Event(event.id, event.name), backgroundColor = chipColor) }
                } else {
                    null
                },
        )
    }
}

@Composable
private fun EventDetailsSkeleton() {
    val loadingLabel = stringResource(Res.string.event_loading)
    CardGrid(
        modifier =
            Modifier.semantics {
                contentDescription = loadingLabel
                liveRegion = LiveRegionMode.Polite
            },
        cardWidth = PagedGridCardWidth.Games,
        userScrollEnabled = false,
        topPadding = Dimens.backTopBarHeightWithInsets,
    ) { columns ->
        item(key = HEADER_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = "header-skeleton") {
            EventHeaderSkeleton()
        }
        item(key = SECTION_TITLE_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = "title-skeleton") {
            TextLineSkeleton(MaterialTheme.typography.h3, widthFraction = SKELETON_SECTION_TITLE_FRACTION)
        }
        items(columns * LOADING_ROWS, key = { "game-skeleton-$it" }, contentType = { "game-skeleton" }) {
            GameCardSkeleton(showTitle = true, titleLines = 2)
        }
    }
}

@Composable
private fun EventHeader(
    event: EventCardModel,
    onWatch: (String) -> Unit,
) {
    EventHeaderLayout(logo = { EventLogo(event.logoUrl, it) }) { modifier, fullWidthWatch ->
        EventHeaderText(event, onWatch, modifier, fullWidthWatch)
    }
}

@Composable
private fun EventHeaderSkeleton() {
    EventHeaderLayout(logo = { EventLogoSkeleton(it) }) { modifier, fullWidthWatch ->
        EventHeaderTextSkeleton(modifier, fullWidthWatch)
    }
}

@Composable
private fun EventHeaderLayout(
    logo: @Composable (modifier: Modifier) -> Unit,
    text: @Composable (Modifier, fullWidthWatch: Boolean) -> Unit,
) {
    val desktop = desktopLayout() != null
    // The desktop layout spans the header across the column like a hero, with its text beside the logo.
    BoxWithConstraints(
        Modifier
            .then(if (desktop) Modifier else Modifier.widthIn(max = Dimens.readableTextWidth))
            .fillMaxWidth()
            .background(surface, CornerShapes.large)
            .padding(Dimens.space4),
    ) {
        if (desktop && maxWidth >= Dimens.giveAwayCardDetailsWidth + Dimens.giveAwayCardWidth + Dimens.space4) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                logo(Modifier.width(Dimens.giveAwayCardDetailsWidth))
                text(Modifier.weight(1f), false)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                logo(Modifier.fillMaxWidth())
                text(Modifier.fillMaxWidth(), !desktop)
            }
        }
    }
}

@Composable
private fun EventHeaderTextSkeleton(
    modifier: Modifier = Modifier,
    fullWidthWatch: Boolean = false,
) {
    val sampleDate = remember { formatEventDate(SkeletonSampleDate.epochSeconds, timeOnly = false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        TextLineSkeleton(
            MaterialTheme.typography.caption,
            widthFraction = SKELETON_STATUS_FRACTION,
            modifier = Modifier.clip(CornerShapes.pill).padding(vertical = Dimens.micro),
        )
        TextLineSkeleton(MaterialTheme.typography.h2, widthFraction = SKELETON_NAME_FRACTION)
        TextLineSkeleton(
            MaterialTheme.typography.body2,
            sampleText = stringResource(Res.string.event_dates_range, sampleDate, sampleDate),
        )
        EventWatchButton(fullWidthWatch, onClick = null)
    }
}

@Composable
private fun EventHeaderText(
    event: EventCardModel,
    onWatch: (String) -> Unit,
    modifier: Modifier = Modifier,
    fullWidthWatch: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        EventStatusTag(event.status)
        Text(event.name, style = MaterialTheme.typography.h2, modifier = Modifier.semantics { heading() })
        Text(eventDates(event.startDate, event.endDate), style = MaterialTheme.typography.body2, color = secondaryText)
        event.watchUrl?.let { url ->
            EventWatchButton(fullWidthWatch, onClick = { onWatch(url) })
        }
    }
}

@Composable
private fun EventWatchButton(
    fullWidth: Boolean,
    onClick: (() -> Unit)?,
) {
    val link = if (onClick == null) Modifier else Modifier.externalLink(onClick)
    PrimaryButton(
        text = stringResource(Res.string.event_watch),
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        trailingIcon = ArrowUpRight,
        modifier =
            Modifier
                // Leave room around the button for its trail and keyboard focus ring.
                .padding(top = Dimens.space1, end = Dimens.space2, bottom = Dimens.space2)
                .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .placeholder(visible = onClick == null, shape = CornerShapes.pill)
                .then(link),
    )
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
        EventsList(SectionState.Success(listOf(PreviewEvent)), {}, {}, grid = rememberLazyGridState(), topInset = 0.dp)
    }
}

@Preview
@Composable
internal fun EventsListLoadingPreview() {
    BraindanceTheme {
        EventsList(SectionState.Loading, {}, {}, grid = rememberLazyGridState(), topInset = 0.dp)
    }
}

@Preview
@Composable
internal fun EventDetailsPreview() {
    BraindanceTheme {
        EventDetails(EventDetail.Ready(PreviewEvent, listOf(GameCardModel(1, "Sample Game", ""))), {}, {}, {}, {})
    }
}

@Preview(widthDp = 720)
@Composable
internal fun EventHeaderPreview() {
    BraindanceTheme { EventHeader(PreviewEvent, {}) }
}

@Preview
@Composable
internal fun EventHeaderTextPreview() {
    BraindanceTheme { EventHeaderText(PreviewEvent, {}) }
}

@Preview
@Composable
internal fun EventWatchButtonPreview() {
    BraindanceTheme { EventWatchButton(fullWidth = false, onClick = {}) }
}

@Preview
@Composable
internal fun EventDetailsTopBarPreview() {
    BraindanceTheme {
        EventDetailsTopBar(
            PreviewEvent,
            rememberLazyGridState(initialFirstVisibleItemIndex = 1),
            loading = false,
            onBack = {},
        )
    }
}

@Preview
@Composable
internal fun EventDetailsSkeletonPreview() {
    BraindanceTheme { EventDetailsSkeleton() }
}

@Preview(widthDp = 720)
@Composable
internal fun EventHeaderSkeletonPreview() {
    BraindanceTheme { EventHeaderSkeleton() }
}

@Preview(widthDp = 720)
@Composable
internal fun EventHeaderLayoutPreview() {
    BraindanceTheme { EventHeaderSkeleton() }
}

@Preview
@Composable
internal fun EventHeaderTextSkeletonPreview() {
    BraindanceTheme { EventHeaderTextSkeleton() }
}
