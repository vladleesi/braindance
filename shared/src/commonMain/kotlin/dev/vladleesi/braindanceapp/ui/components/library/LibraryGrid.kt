// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.repository.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.persistence.library.LibrarySync
import dev.vladleesi.braindanceapp.persistence.library.SyncStatus
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_loading
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.ui.components.LOADING_ROWS
import dev.vladleesi.braindanceapp.ui.components.PagedGrid
import dev.vladleesi.braindanceapp.ui.components.PagedGridCardWidth
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryAccount
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import dev.vladleesi.braindanceapp.ui.viewmodels.MoreResults
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerMore
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerPhase
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerState
import dev.vladleesi.braindanceapp.utils.observePointerType
import dev.vladleesi.braindanceapp.utils.rememberLazyCacheWindow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

/** The room between rows of Library cards, which carry two lines of title and a label each, as the design has it. */
private val LibraryRowGap = Dimens.space5

/** How a failed read of the next page reads in the grid's own error line. */
internal fun PagerMore.toMoreResults(): MoreResults =
    when (this) {
        PagerMore.None -> MoreResults.None
        PagerMore.Available -> MoreResults.Available
        PagerMore.Loading -> MoreResults.Loading
        is PagerMore.Failed -> MoreResults.Failed(failure.toDataError())
    }

internal fun LibraryReadFailure.toDataError(): DataError =
    when (this) {
        LibraryReadFailure.Network -> DataError.Network
        LibraryReadFailure.TooManyRequests -> DataError.RateLimited
        LibraryReadFailure.Unavailable -> DataError.Server
        LibraryReadFailure.NotFound -> DataError.NotFound
        LibraryReadFailure.Unreadable, LibraryReadFailure.SignedOut -> DataError.Unknown
    }

/**
 * The room a [fullSpanItem] leaves under it. A grid puts [LibraryRowGap] between its lines on its own. A list of rows
 * has none between rows, so the grid has no gap, and each line above the rows brings its own room.
 */
internal val LocalHeaderItemGap = compositionLocalOf { 0.dp }

/** A line that spans the grid's whole width, with the room under it that [LocalHeaderItemGap] gives. */
internal fun LazyGridScope.fullSpanItem(
    key: String,
    contentType: String = key,
    content: @Composable () -> Unit,
) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = contentType) {
        Box(Modifier.padding(bottom = LocalHeaderItemGap.current)) { content() }
    }
}

/** How much of a larger text size a card's minimum width follows: half, so 200% text has two covers across. */
private const val CARD_WIDTH_TEXT_SHARE = 0.5f

/**
 * The covers' minimum width, wider as the text grows. A title is set in the text size, so at 200% a column that suits
 * 100% has no room for a long word, and the word would be broken in the middle. Fewer, wider covers give it the room.
 */
internal fun PagedGridCardWidth.scaledForText(fontScale: Float): PagedGridCardWidth {
    val factor = 1f + (fontScale - 1f).coerceAtLeast(0f) * CARD_WIDTH_TEXT_SHARE
    return PagedGridCardWidth(compact = compact * factor, large = large * factor)
}

/**
 * The toolbar's line, which is the same item while the first page is read and after it: the same key and shape, so the
 * search field, an open sort menu and what was typed stay through the change, and nothing under it moves. While
 * [loading] it carries the words a screen reader says for the wait, over the toolbar and with no room of their own.
 */
internal fun LazyGridScope.toolbarItem(
    loading: Boolean,
    toolbar: @Composable () -> Unit,
) {
    fullSpanItem("toolbar") {
        Box {
            toolbar()
            if (loading) {
                val description = stringResource(Res.string.library_loading)
                Box(Modifier.size(1.dp).semantics { contentDescription = description })
            }
        }
    }
}

/** The content type of an item that holds a [LibraryMessageBlock], which the grid finds to centre it. */
private const val BLOCK_CONTENT_TYPE = "block"

/**
 * A line that holds a [LibraryMessageBlock]: the empty, signed-out, failure and not-found states. The grid tells the
 * block how much room is left under the items above it, so it can stand centred in that room.
 */
internal fun LazyGridScope.blockItem(
    key: String,
    content: @Composable () -> Unit,
) {
    // Nothing follows a block, so it keeps no room under it, and the free height it centres in stays whole.
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = BLOCK_CONTENT_TYPE) { content() }
}

/**
 * The height a [LibraryMessageBlock] has to stand centred in: what the grid's viewport has left under the items above
 * the block. It is `null` where nothing provides it, such as a preview, and [Dp.Unspecified] until the first layout has
 * said, which the block waits for before it shows so it never draws at the top and then moves.
 */
internal val LocalLibraryFreeHeight = compositionLocalOf<Dp?> { null }

@Composable
private fun rememberFreeHeight(state: LazyGridState): Dp {
    val density = LocalDensity.current
    val measured by remember(state, density) {
        derivedStateOf {
            val info = state.layoutInfo
            val block = info.visibleItemsInfo.firstOrNull { it.contentType == BLOCK_CONTENT_TYPE }
            // Scrolled past the first item the top of the block is not known from what is visible, and a block that
            // fits cannot scroll, so the last height stands.
            if (block == null || state.firstVisibleItemIndex != 0) {
                null
            } else {
                val top = block.offset.y + state.firstVisibleItemScrollOffset
                with(density) { (info.viewportSize.height - info.afterContentPadding - top).coerceAtLeast(0).toDp() }
            }
        }
    }
    val laidOut by remember(state) { derivedStateOf { state.layoutInfo.viewportSize.height > 0 } }
    var kept by remember { mutableStateOf(Dp.Unspecified) }
    val now = measured
    if (now != null && now != kept) SideEffect { kept = now }
    return freeHeightOf(measured = now, kept = kept, laidOut = laidOut)
}

/**
 * The room a block centres in. [measured] is what the grid shows now, and [kept] what it last showed. Before the first
 * layout nothing is known, so the block waits one pass ([Dp.Unspecified]) and does not draw at the top and then move.
 * Once the grid has laid out and still cannot say, because the block starts below the fold and has never been on
 * screen at the top, there is no room to centre in: it is as tall as it needs ([Dp.Zero]) and shows. It never stays
 * waiting, which left a page's empty block invisible for good.
 */
internal fun freeHeightOf(
    measured: Dp?,
    kept: Dp,
    laidOut: Boolean,
): Dp =
    when {
        measured != null -> measured
        kept != Dp.Unspecified -> kept
        laidOut -> 0.dp
        else -> Dp.Unspecified
    }

/** What tests find a grid's placeholder cards by. A list's placeholder rows have [ROW_SKELETON_TAG]. */
internal const val CARD_SKELETON_TAG = "library-card-skeleton"

/**
 * Puts the grid back where it was left once its games arrive, when the page was shown waiting for them. A page that
 * comes back after its process was killed, or after another part was shown, gets its saved position at once, but the
 * wait has only a header and a few placeholders, so that position is past the end, and the grid clamps to it and keeps
 * the clamp. The position is kept apart from the grid's own, and asked for when there are games.
 *
 * It is kept in saved state too, because the activity can be recreated during the wait (dark mode, font size,
 * language), and then the grid state that is saved is the clamped one. While the page is not waiting the kept position
 * follows the grid, so a wait that comes later restores where the page was. Once the restore has run nothing is
 * pending, and a later recreation does not scroll the person back.
 */
@Composable
private fun RestoreAfterTheWait(
    state: LazyGridState,
    waiting: Boolean,
) {
    var index by rememberSaveable { mutableIntStateOf(state.firstVisibleItemIndex) }
    var offset by rememberSaveable { mutableIntStateOf(state.firstVisibleItemScrollOffset) }
    var pending by rememberSaveable { mutableStateOf(waiting) }
    LaunchedEffect(state, waiting) {
        if (waiting) {
            pending = true
            return@LaunchedEffect
        }
        if (pending) {
            pending = false
            val leftTheTop = index > 0 || offset > 0
            if (leftTheTop) state.scrollToItem(index, offset)
        }
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { (firstIndex, firstOffset) ->
                index = firstIndex
                offset = firstOffset
            }
    }
}

/** How many placeholder rows a list shows on its first load, more than a phone's screen holds. */
private const val LIST_LOADING_ROWS = 12

/**
 * The grid every Library page shows: [header] items first, scrolling with it, then the cards of [pager], or the
 * placeholders while it loads. In the [LibraryViewMode.List] mode it is one column of rows with no gap between them,
 * [card] drawing a row, and a hairline closes the last. Paging is automatic. Switching the mode keeps the first game
 * that was in view in view, and reads nothing. The placeholder cards have a line for a label as the cards do, unless
 * [cardsHaveLabels] says the page has none, as a status shelf has none.
 */
@Composable
@Suppress("LongParameterList")
internal fun LibraryGrid(
    pager: PagerState<LibraryItem>?,
    skeleton: Boolean,
    gridState: LazyGridState,
    onLoadMore: () -> Unit,
    onRetryMore: () -> Unit,
    header: LazyGridScope.(sidePadding: Dp) -> Unit,
    modifier: Modifier = Modifier,
    mode: LibraryViewMode = LibraryViewMode.Grid,
    cardsHaveLabels: Boolean = true,
    card: @Composable (LibraryItem) -> Unit,
) {
    val cardWidth = PagedGridCardWidth.Games.scaledForText(LocalDensity.current.fontScale)
    val asRows = mode == LibraryViewMode.List
    val rowGap = if (asRows) 0.dp else LibraryRowGap
    val columns = if (asRows) 1 else null
    val placeholder: @Composable () -> Unit =
        if (asRows) {
            { LibraryRowSkeleton() }
        } else {
            { Box(Modifier.testTag(CARD_SKELETON_TAG)) { LibraryCardSkeleton(showLabel = cardsHaveLabels) } }
        }
    CompositionLocalProvider(LocalHeaderItemGap provides if (asRows) LibraryRowGap else 0.dp) {
        val items = if (skeleton) emptyList() else pager?.items.orEmpty()
        RestoreAfterTheWait(state = gridState, waiting = skeleton)
        KeepFirstGameInView(state = gridState, mode = mode, gameIds = items.map { it.gameId })
        CompositionLocalProvider(LocalLibraryFreeHeight provides rememberFreeHeight(gridState)) {
            // One grid for the wait and for the games, so what the header holds, such as a focused search field, is
            // the same through the change and nothing is built again.
            PagedGrid(
                items = items,
                more = pager?.more?.toMoreResults()?.takeIf { !skeleton } ?: MoreResults.None,
                itemKey = { it.gameId },
                onLoadMore = onLoadMore,
                onRetry = onRetryMore,
                skeleton = placeholder,
                modifier = modifier,
                state = gridState,
                cacheWindow = rememberLazyCacheWindow(),
                cardWidth = cardWidth,
                rowGap = rowGap,
                fixedColumns = columns,
                placeholderRows = if (skeleton) (if (asRows) LIST_LOADING_ROWS else LOADING_ROWS) else null,
                header = header,
                footer = {
                    val closesTheRows = asRows && items.isNotEmpty()
                    if (closesTheRows) {
                        item(key = "closing-rule", span = { GridItemSpan(maxLineSpan) }) { LibraryRowRule() }
                    }
                },
                itemContent = card,
            )
        }
    }
}

/**
 * What Try again does on a Library page: reads the stored session again when it could not be read, since nothing can be
 * synced for an account that is not known, and otherwise syncs and then reads the page again.
 */
internal fun CoroutineScope.libraryRetry(
    account: LibraryAccount,
    sync: LibrarySync,
    retryAccount: () -> Unit,
    refresh: () -> Unit,
): () -> Unit =
    {
        if (account == LibraryAccount.Unreadable) {
            retryAccount()
        } else {
            launch {
                sync.refreshNow()
                refresh()
            }
        }
    }

/** Whether the first read of a page is still going, with nothing to show yet. */
internal fun PagerState<*>?.isFirstLoad(): Boolean = this == null || (phase is PagerPhase.Loading && items.isEmpty())

/**
 * The line above a page that says why it may be out of date. It shows only while [hasData], so a screen that shows
 * its first failure never shows two. While a sync is under way the line that was showing stays, so it does not flicker
 * with each attempt.
 */
@Composable
internal fun rememberBanner(
    status: SyncStatus,
    reloadFailed: Boolean,
    hasData: Boolean,
): LibraryBannerKind? {
    var last by remember { mutableStateOf<LibraryBannerKind?>(null) }
    val kind =
        when (status) {
            SyncStatus.Syncing -> last
            SyncStatus.Idle -> if (reloadFailed) LibraryBannerKind.Stale else null
            is SyncStatus.Offline ->
                if (status.pending > 0) LibraryBannerKind.Pending(status.pending) else LibraryBannerKind.LastSynced
            is SyncStatus.Failed -> LibraryBannerKind.Stale
        }
    if (status != SyncStatus.Syncing) last = kind
    return kind.takeIf { hasData }
}

/**
 * Binds a page's [inputs] and life to [key], its view model. What the player set before, such as after the app was
 * restored, goes to the view model first, and then it loads: it reads nothing until an account is known, and then
 * reads with those values. Each time the page is shown it checks whether anything changed, and once when a sync that
 * ran while the page was shown ends with its first card still on screen ([firstCardVisible]).
 */
@Composable
internal fun BindPage(
    key: Any,
    model: PageModel,
    inputs: SectionInputs,
    syncStatus: SyncStatus,
    firstCardVisible: () -> Boolean,
) {
    DisposableEffect(key) {
        model.setSort(inputs.sort)
        model.setSearch(inputs.search.text.toString())
        model.load()
        onDispose {}
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.revalidate() }
    LaunchedEffect(key) { snapshotFlow { inputs.search.text.toString() }.collect(model.setSearch) }
    LaunchedEffect(key, inputs.sort) { model.setSort(inputs.sort) }
    val resumed =
        LocalLifecycleOwner.current.lifecycle
            .currentStateAsState()
            .value
            .isAtLeast(Lifecycle.State.RESUMED)
    var wasSyncing by remember { mutableStateOf(false) }
    LaunchedEffect(syncStatus) {
        val syncing = syncStatus == SyncStatus.Syncing
        val justEnded = wasSyncing && !syncing
        if (justEnded && resumed && firstCardVisible()) model.revalidate()
        wasSyncing = syncing
    }
}

/**
 * Pull to refresh for touch: [onRefresh] runs while the indicator shows. A mouse wheel or trackpad overscroll has no
 * release that ends the pull, so it would leave the indicator part-way down: the pull follows the latest pointer.
 */
@OptIn(ExperimentalMaterialApi::class)
@Composable
internal fun PullToRefresh(
    enabled: Boolean,
    onRefresh: suspend () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var mouse by remember { mutableStateOf(false) }
    val state =
        rememberPullRefreshState(
            refreshing = refreshing,
            onRefresh = {
                refreshing = true
                scope.launchRefresh(onRefresh) { refreshing = false }
            },
        )
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .observePointerType { isMouse -> mouse = isMouse }
                .pullRefresh(state, enabled = enabled && !mouse),
    ) {
        content()
        PullRefreshIndicator(
            refreshing = refreshing,
            state = state,
            modifier = Modifier.padding(top = Dimens.statusBarInsets).align(Alignment.TopCenter),
        )
    }
}

private fun CoroutineScope.launchRefresh(
    onRefresh: suspend () -> Unit,
    done: () -> Unit,
) {
    launch {
        try {
            onRefresh()
        } finally {
            done()
        }
    }
}

private val PreviewSheetHeight = 640.dp

private fun previewItem(
    id: Long,
    name: String,
    standing: GameStanding,
) = LibraryItem(
    id,
    standing,
    LibraryGameFacts(name, coverUrl = null, release = null, adult = false),
    addedOn = LocalDate.parse("2026-12-14"),
)

private val PreviewItems =
    listOf(
        previewItem(id = 1, "Hollow Knight: Silksong", GameStanding.InCollection(LibraryStatus.Playing)),
        previewItem(id = 2, "Hades II", GameStanding.InCollection(LibraryStatus.Backlog)),
        previewItem(id = 3, "Celeste", GameStanding.InCollection(LibraryStatus.Completed)),
        previewItem(id = 4, "Balatro", GameStanding.InCollection(LibraryStatus.Playing)),
    )

private val PreviewPager =
    PagerState(
        sort = LibrarySort.Added,
        searchText = "",
        query = null,
        phase = PagerPhase.Ready,
        items = PreviewItems,
        total = PreviewItems.size,
        more = PagerMore.None,
        reloading = false,
        reloadFailed = false,
    )

@Composable
private fun LibraryGridPreviewFrame(
    darkTheme: Boolean,
    skeleton: Boolean,
    mode: LibraryViewMode = LibraryViewMode.Grid,
) {
    BraindanceTheme(darkTheme = darkTheme) {
        Box(Modifier.height(PreviewSheetHeight).background(background)) {
            LibraryGrid(
                pager = PreviewPager,
                skeleton = skeleton,
                gridState = rememberLazyGridState(),
                onLoadMore = {},
                onRetryMore = {},
                header = {},
                mode = mode,
            ) { item ->
                LibraryGameEntry(
                    mode = mode,
                    item = item,
                    cardLabel = (item.standing as? GameStanding.InCollection)?.status?.name,
                    showRelease = false,
                    onList = false,
                    onOpen = {},
                    onQuickAction = {},
                    quickActionFocus = remember { FocusRequester() },
                )
            }
        }
    }
}

@Preview
@Composable
internal fun LibraryGridDarkPreview() = LibraryGridPreviewFrame(darkTheme = true, skeleton = false)

@Preview
@Composable
internal fun LibraryGridLightPreview() = LibraryGridPreviewFrame(darkTheme = false, skeleton = false)

@Preview
@Composable
internal fun LibraryGridSkeletonPreview() = LibraryGridPreviewFrame(darkTheme = true, skeleton = true)

@Preview
@Composable
internal fun LibraryGridRowsPreview() =
    LibraryGridPreviewFrame(darkTheme = true, skeleton = false, mode = LibraryViewMode.List)
