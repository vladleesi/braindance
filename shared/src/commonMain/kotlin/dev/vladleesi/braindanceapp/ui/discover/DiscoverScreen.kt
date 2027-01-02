// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.discover

import ChevronLeft
import Close
import Search
import SlidersHorizontal
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridDefaults
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.discover_advanced_filters_coming_soon
import dev.vladleesi.braindanceapp.resources.discover_filter_genre
import dev.vladleesi.braindanceapp.resources.discover_filter_platform
import dev.vladleesi.braindanceapp.resources.discover_filter_release_date
import dev.vladleesi.braindanceapp.resources.discover_filters_tag
import dev.vladleesi.braindanceapp.resources.discover_genres_description
import dev.vladleesi.braindanceapp.resources.discover_genres_title
import dev.vladleesi.braindanceapp.resources.discover_kicker
import dev.vladleesi.braindanceapp.resources.discover_popular_all_time
import dev.vladleesi.braindanceapp.resources.discover_recommendations_description
import dev.vladleesi.braindanceapp.resources.discover_recommendations_title
import dev.vladleesi.braindanceapp.resources.discover_search_clear
import dev.vladleesi.braindanceapp.resources.discover_search_close
import dev.vladleesi.braindanceapp.resources.discover_search_placeholder
import dev.vladleesi.braindanceapp.resources.discover_top_games
import dev.vladleesi.braindanceapp.resources.discover_top_games_of_year
import dev.vladleesi.braindanceapp.resources.navigation_discover
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.components.ComingSoonAction
import dev.vladleesi.braindanceapp.ui.components.ComingSoonCard
import dev.vladleesi.braindanceapp.ui.components.ComingSoonCardMaxWidth
import dev.vladleesi.braindanceapp.ui.components.GamesShelf
import dev.vladleesi.braindanceapp.ui.components.LabelledCardWidth
import dev.vladleesi.braindanceapp.ui.components.PlaceholderChips
import dev.vladleesi.braindanceapp.ui.components.SearchBar
import dev.vladleesi.braindanceapp.ui.components.SearchFieldIcon
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TitleCardWidth
import dev.vladleesi.braindanceapp.ui.components.TopLevelTopAppBar
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.pageWidth
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
import dev.vladleesi.braindanceapp.ui.search.SearchError
import dev.vladleesi.braindanceapp.ui.search.SearchNoResults
import dev.vladleesi.braindanceapp.ui.search.SearchQueryState
import dev.vladleesi.braindanceapp.ui.search.SearchResultsGrid
import dev.vladleesi.braindanceapp.ui.search.SearchResultsSkeleton
import dev.vladleesi.braindanceapp.ui.search.SearchState
import dev.vladleesi.braindanceapp.ui.search.rememberSearchQuery
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.secondary
import dev.vladleesi.braindanceapp.utils.keyboardPadding
import dev.vladleesi.braindanceapp.utils.observePointerType
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Discover with game search. [search] holds the typed text, which survives recreation, and [searchViewModel] searches
 * it and holds the results. Without a query that can be searched, Discover shows its own content: the shelves
 * [discoverViewModel] loads when the screen opens, then the features on the way.
 */
@Composable
fun DiscoverScreen(
    modifier: Modifier,
    searchViewModel: GameSearchViewModel = koinViewModel(),
    search: SearchQueryState = rememberSearchQuery(),
    discoverViewModel: DiscoverViewModel = koinViewModel(),
) {
    var query by search::text
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val navigator = LocalNavigator.current
    val scrollState = rememberScrollState()
    val searchState by searchViewModel.state.collectAsStateWithLifecycle()
    // Each search starts at the top; its own position survives leaving the screen, as for a game opened from it.
    val resultsQuery = (searchState as? SearchState.Results)?.query
    val resultsState = rememberSaveable(resultsQuery, saver = LazyGridState.Saver) { LazyGridState() }

    // The shelves load once, when Discover first opens, and a section that failed while the app was away loads again.
    LaunchedEffect(Unit) { discoverViewModel.load() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { discoverViewModel.appStopped() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { discoverViewModel.appResumed() }
    val topOfYear by discoverViewModel.topOfYear.collectAsStateWithLifecycle()
    val allTime by discoverViewModel.allTime.collectAsStateWithLifecycle()

    // Covers typing, clearing, leaving search, and a query restored with the screen.
    LaunchedEffect(query) {
        searchViewModel.onQueryChange(query)
    }
    DiscoverSearchFocusRequests(focusRequester = searchFocusRequester)

    // Search is in use while the field has focus or holds a query, including after a search was submitted.
    val isSearchActive = isFocused || query.isNotEmpty()
    val hideKeyboard: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus()
    }
    val leaveSearch: () -> Unit = {
        hideKeyboard()
        query = ""
    }
    val clearSearch = rememberSearchRestart(searchFocusRequester) { query = "" }

    // Back first closes the keyboard (the system does that), then leaves search, and only then leaves the screen.
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = isSearchActive,
        onBackCompleted = leaveSearch,
    )

    Column(modifier = modifier.fillMaxSize()) {
        SpacerStatusBarInsets()
        PhoneDiscoverHeader(
            isSearchActive = isSearchActive,
            searchField = search.textField,
            onSubmit = { submitted ->
                hideKeyboard()
                searchViewModel.onSearch(submitted)
            },
            scrolledContent = if (searchState == SearchState.Idle) scrollState else resultsState,
            focusRequester = searchFocusRequester,
            onFocusChanged = { focused -> isFocused = focused },
            onLeaveSearch = leaveSearch,
            onClearSearch = clearSearch,
            onProfileClick = { navigator.navigate(ProfileRoute) },
        )
        DiscoverContent(
            searchState = searchState,
            scrollState = scrollState,
            resultsState = resultsState,
            shelves =
                DiscoverShelves(
                    topOfYear = topOfYear,
                    allTime = allTime,
                    onRetryTopOfYear = discoverViewModel::loadTopOfYear,
                    onRetryAllTime = discoverViewModel::loadAllTime,
                ),
            onGameClick = { id -> navigator.navigate(GameDetailsRoute(id)) },
            onLoadMore = searchViewModel::loadMore,
            onRetry = searchViewModel::retry,
            // The keyboard covers half the results on a phone. Scrolling them puts it away, as searching does.
            onResultsTouchScroll = hideKeyboard,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Discover's own content while nothing is searched; otherwise the search's placeholders, results, or message. A touch
 * scroll through results calls [onResultsTouchScroll]; mouse and trackpad scrolling leave the search field as it is,
 * so typing continues.
 */
@Suppress("LongParameterList")
@Composable
private fun DiscoverContent(
    searchState: SearchState,
    scrollState: ScrollState,
    resultsState: LazyGridState,
    shelves: DiscoverShelves,
    onGameClick: (id: Int) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onResultsTouchScroll: () -> Unit,
    modifier: Modifier,
) {
    when (searchState) {
        SearchState.Idle ->
            DiscoverPlaceholders(
                shelves = shelves,
                onGameClick = onGameClick,
                scrollState = scrollState,
                modifier = modifier,
            )
        is SearchState.Loading -> SearchResultsSkeleton(modifier = modifier)
        is SearchState.Results -> {
            var isTouch by remember { mutableStateOf(false) }
            val onTouchScroll by rememberUpdatedState(onResultsTouchScroll)
            LaunchedEffect(resultsState) {
                snapshotFlow { resultsState.isScrollInProgress }
                    .filter { scrolling -> scrolling && isTouch }
                    .collect { onTouchScroll() }
            }
            SearchResultsGrid(
                games = searchState.games,
                more = searchState.more,
                onGameClick = onGameClick,
                onLoadMore = onLoadMore,
                onRetry = onRetry,
                modifier = modifier.observePointerType { isMouse -> isTouch = !isMouse },
                state = resultsState,
                cacheWindow = LazyGridDefaults.cacheWindow(resultsState),
            )
        }
        is SearchState.Empty -> SearchNoResults(modifier = modifier)
        is SearchState.Error -> SearchError(error = searchState.error, onRetry = onRetry, modifier = modifier)
    }
}

/** Clears the field while it holds text; otherwise the slot stays free for the text. */
@Composable
private fun SearchClearIcon(
    visible: Boolean,
    onClear: () -> Unit,
) {
    if (visible) {
        SearchFieldIcon(
            imageVector = Close,
            label = stringResource(Res.string.discover_search_clear),
            onClick = onClear,
        )
    }
}

/**
 * Discover's title and search field on phones and tablets. While search is in use, [isSearchActive], the title gives
 * its row to the field, which moves to the top with more room for the content above the keyboard. Escape, Back, and
 * the chevron call [onLeaveSearch]. The field submits only text that is not blank.
 */
@Suppress("LongParameterList")
@Composable
private fun PhoneDiscoverHeader(
    isSearchActive: Boolean,
    searchField: TextFieldState,
    onSubmit: (String) -> Unit,
    scrolledContent: ScrollableState,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    onLeaveSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onProfileClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    DiscoverTitle(visible = !isSearchActive, onProfileClick = onProfileClick)
    SearchHeader(scrolledContent = scrolledContent) {
        SearchBar(
            state = searchField,
            onSearch = { submitted -> if (submitted.isNotBlank()) onSubmit(submitted) },
            placeholder = stringResource(Res.string.discover_search_placeholder),
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { state ->
                        focused = state.isFocused
                        onFocusChanged(state.isFocused)
                    }.onPreviewKeyEvent { event ->
                        // Escape leaves search on a hardware keyboard, as back and the chevron do.
                        val leaves = focused && event.key == Key.Escape && event.type == KeyEventType.KeyDown
                        if (leaves) onLeaveSearch()
                        leaves
                    },
            leadingIcon = { SearchLeadingIcon(isSearchActive = isSearchActive, onLeaveSearch = onLeaveSearch) },
            trailingIcon = { SearchClearIcon(visible = searchField.text.isNotEmpty(), onClear = onClearSearch) },
        )
        DiscoverFiltersAction()
    }
}

/** Advanced filters, announced but not available yet. */
@Composable
private fun DiscoverFiltersAction() {
    ComingSoonAction(
        imageVector = SlidersHorizontal,
        label = stringResource(Res.string.discover_advanced_filters_coming_soon),
        filled = true,
    )
}

/**
 * A search action anywhere in the app (Navigator.openSearch) focuses Discover's field through [focusRequester], which
 * opens the keyboard on touch devices. Reaching Discover any other way leaves it closed. Asking again, such as after
 * the keyboard was put away while the field kept focus, opens it again.
 */
@Composable
private fun DiscoverSearchFocusRequests(focusRequester: FocusRequester) {
    val navigator = LocalNavigator.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isSearchFocusRequested by navigator.isSearchFocusRequested.collectAsStateWithLifecycle()
    LaunchedEffect(isSearchFocusRequested) {
        if (isSearchFocusRequested) {
            focusRequester.requestFocus()
            // The field starts its text input session in the frame after it gains focus. A keyboard request before
            // then is dropped on Android when Discover has just been opened.
            withFrameNanos {}
            keyboardController?.show()
            navigator.onSearchFocused()
        }
    }
}

/**
 * Clearing that starts the search over: [onClear] empties the query, and the field keeps or regains focus, so the back
 * chevron stays the only way out. The two buttons never do the same thing, even after a submitted search has put the
 * keyboard away.
 */
@Composable
private fun rememberSearchRestart(
    focusRequester: FocusRequester,
    onClear: () -> Unit,
): () -> Unit {
    val coroutineScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val clear by rememberUpdatedState(onClear)
    return remember(focusRequester, keyboardController) {
        {
            clear()
            coroutineScope.launch {
                focusRequester.requestFocus()
                // As for a requested search: the keyboard opens only once the field has its input session.
                withFrameNanos {}
                keyboardController?.show()
            }
        }
    }
}

/** The search icon at rest; while search is in use, a back chevron that leaves it. */
@Composable
private fun SearchLeadingIcon(
    isSearchActive: Boolean,
    onLeaveSearch: () -> Unit,
) {
    Crossfade(targetState = isSearchActive) { active ->
        if (active) {
            SearchFieldIcon(
                imageVector = ChevronLeft,
                label = stringResource(Res.string.discover_search_close),
                onClick = onLeaveSearch,
            )
        } else {
            SearchFieldIcon(imageVector = Search)
        }
    }
}

/**
 * The title and avatar. While search is in use they give their row to the field, which moves to the top
 * with more room for the content above the keyboard; a small gap then keeps the field clear of the status bar.
 */
@Composable
private fun DiscoverTitle(
    visible: Boolean,
    onProfileClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
    ) {
        TopLevelTopAppBar(
            title = stringResource(Res.string.navigation_discover),
            kicker = stringResource(Res.string.discover_kicker),
            onProfileClick = onProfileClick,
        )
    }
    AnimatedVisibility(
        visible = !visible,
        enter = expandVertically(expandFrom = Alignment.Top),
        exit = shrinkVertically(shrinkTowards = Alignment.Top),
    ) {
        Spacer(Modifier.height(Dimens.space2))
    }
}

/**
 * The row under the title that holds the search field and its actions. The space under it is where [scrolledContent]
 * passes out of view, and a hairline across the whole width marks that edge only while something is scrolled under
 * it. The scroll position is read while drawing, so scrolling does not recompose the header. The field starts at the
 * page column's edge and keeps a readable width.
 */
@Composable
private fun SearchHeader(
    scrolledContent: ScrollableState,
    content: @Composable RowScope.() -> Unit,
) {
    val gutter = pageGutter()
    val hairline = secondary
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (scrolledContent.canScrollBackward) {
                        val stroke = Dimens.one.toPx()
                        val y = size.height - stroke / 2
                        drawLine(hairline, Offset(0f, y), Offset(size.width, y), stroke)
                    }
                }.pageWidth(gutter)
                // The trailing icon button's own inset completes the gutter, as in the top bar.
                .padding(start = gutter, end = gutter - Dimens.space3, bottom = Dimens.space3),
    ) {
        Row(
            modifier = Modifier.widthIn(max = Dimens.readableTextWidth),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** What Discover's shelves show, and how each tries again. */
internal class DiscoverShelves(
    val topOfYear: SectionState<TopGames>,
    val allTime: SectionState<GameCardModel>,
    val onRetryTopOfYear: () -> Unit,
    val onRetryAllTime: () -> Unit,
)

/**
 * The filters, the top games of the year, Popular of all time, and the features on the way. The shelves scroll through
 * the page gutter, so they take the page width and inset their own cards.
 */
@Composable
private fun DiscoverPlaceholders(
    shelves: DiscoverShelves,
    onGameClick: (id: Int) -> Unit,
    scrollState: ScrollState,
    modifier: Modifier,
) {
    val navigator = LocalNavigator.current
    val gutter = pageGutter()
    val year = shelves.topOfYear.year()
    // Keep the viewport above the keyboard so the content can scroll clear of it.
    Box(modifier.keyboardPadding()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(top = Dimens.space1, bottom = Dimens.space8),
            verticalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            Column(modifier = Modifier.pageWidth(gutter), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlaceholderChips(
                    labels =
                        listOf(
                            stringResource(Res.string.discover_filter_platform),
                            stringResource(Res.string.discover_filter_genre),
                            stringResource(Res.string.discover_filter_release_date),
                        ),
                    note = stringResource(Res.string.discover_advanced_filters_coming_soon),
                )
                Tag(
                    text = stringResource(Res.string.discover_filters_tag),
                    modifier = Modifier.padding(horizontal = gutter),
                )
            }
            GamesShelf(
                title =
                    year?.let { stringResource(Res.string.discover_top_games_of_year, it.toString()) }
                        ?: stringResource(Res.string.discover_top_games),
                state = shelves.topOfYear.cards(),
                cardWidth = LabelledCardWidth,
                showRank = true,
                showLabel = false,
                onRetry = shelves.onRetryTopOfYear,
                seeAllRoute = null,
                onSeeAll = navigator::navigate,
                onGameClick = onGameClick,
                gutter = gutter,
                modifier = Modifier.pageWidth(gutter),
            )
            GamesShelf(
                title = stringResource(Res.string.discover_popular_all_time),
                state = shelves.allTime,
                cardWidth = TitleCardWidth,
                showRank = false,
                showLabel = false,
                onRetry = shelves.onRetryAllTime,
                seeAllRoute = CompilationRoute(Compilation.AllTime),
                onSeeAll = navigator::navigate,
                onGameClick = onGameClick,
                gutter = gutter,
                modifier = Modifier.pageWidth(gutter),
            )
            Column(
                modifier = Modifier.pageColumn(gutter),
                verticalArrangement = Arrangement.spacedBy(Dimens.space4),
            ) {
                ComingSoonCard(
                    title = stringResource(Res.string.discover_recommendations_title),
                    description = stringResource(Res.string.discover_recommendations_description),
                    maxWidth = ComingSoonCardMaxWidth,
                )
                ComingSoonCard(
                    title = stringResource(Res.string.discover_genres_title),
                    description = stringResource(Res.string.discover_genres_description),
                    maxWidth = ComingSoonCardMaxWidth,
                )
            }
        }
    }
}
