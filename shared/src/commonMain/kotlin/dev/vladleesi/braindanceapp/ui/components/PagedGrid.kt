// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridDefaults
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.system.isLargeWindow
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.MoreResults
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.utils.keyboardPadding
import dev.vladleesi.braindanceapp.utils.rememberLazyCacheWindow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

private val ColumnGap = Dimens.space3
private val RowGap = Dimens.space4

/** Placeholder rows while the first page loads; the grid shows only those that fit. */
internal const val LOADING_ROWS = 6

/** The next page starts loading this many cards before the end, about two rows, so scrolling rarely reaches it. */
private const val PREFETCH_DISTANCE = 10

/** The content type of a card, which the grid and what keeps a place in it tell from the lines around the cards. */
internal const val CARD_CONTENT_TYPE = "card"
private const val SKELETON_CONTENT_TYPE = "card_skeleton"
private const val FOOTER_CONTENT_TYPE = "footer"

private val GridTopPadding = Dimens.space1
private val GridBottomPadding = Dimens.space8

/**
 * Places a message shown in a [PagedGrid]'s place, such as an empty list or an error, where its first card would
 * start: in the page column with the [gutter], below the same top padding.
 */
fun Modifier.pagedGridMessage(gutter: Dp): Modifier =
    pageColumn(gutter).padding(top = GridTopPadding, bottom = GridBottomPadding)

/** Cards in a [PagedGrid] are at least this wide; the grid fits as many columns as the window allows. */
data class PagedGridCardWidth(
    val compact: Dp,
    val large: Dp,
) {
    companion object {
        /** Game covers: three columns on phones; wider windows show larger covers, like the desktop Home grids. */
        val Games = PagedGridCardWidth(compact = 100.dp, large = 150.dp)

        /** Landscape giveaway cards: one column on phones. */
        val Giveaways = PagedGridCardWidth(compact = 272.dp, large = 272.dp)
    }
}

/**
 * [items] as a grid of cards in order, for lists that load page by page. [header] adds full-width items before the
 * cards, such as a top bar and a toolbar: they scroll with the grid and do not count toward the cards that decide
 * when the next page is requested. It gets the grid's side padding, so an item can reach the screen's edges with
 * [bleedPast]. While [more] items are available,
 * [skeleton] placeholders complete the last row and add one more, and the next page is requested through [onLoadMore]
 * as the grid nears its end, so scrolling rarely waits for it. A failed page shows its error with [onRetry] below the
 * loaded cards, which stay in place. Cards need unique, stable keys from [itemKey]. [fixedColumns] sets the column
 * count and so does not follow the window's width, as a list of rows needs one. A page whose top bar is in the [header]
 * passes no [topPadding], so its bar stands as high as on every other page. [footer] adds items after the cards and
 * what follows them. While [placeholderRows] is set, the grid shows that many rows of [skeleton] and nothing else, in
 * place, so a page that goes from loading to loaded keeps its grid, and what the header holds, instead of building them
 * again.
 */
@Suppress("LongParameterList")
@Composable
fun <T> PagedGrid(
    items: List<T>,
    more: MoreResults,
    itemKey: (T) -> Any,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    skeleton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    cacheWindow: LazyLayoutCacheWindow = rememberLazyCacheWindow(),
    cardWidth: PagedGridCardWidth = PagedGridCardWidth.Games,
    topPadding: Dp = GridTopPadding,
    rowGap: Dp = RowGap,
    fixedColumns: Int? = null,
    placeholderRows: Int? = null,
    header: LazyGridScope.(sidePadding: Dp) -> Unit = {},
    footer: LazyGridScope.() -> Unit = {},
    itemContent: @Composable (T) -> Unit,
) {
    val loadMore by rememberUpdatedState(onLoadMore)
    val itemCount = items.size
    // Where each card is among the cards, so header items, placeholders and the footer never count as cards.
    val positions = remember(items) { items.withIndex().associate { (index, item) -> itemKey(item) to index } }
    // Restarts only when cards are added or the paging state changes; scrolling is read outside composition.
    LaunchedEffect(state, itemCount, more) {
        val cannotLoadMore = more != MoreResults.Available || placeholderRows != null
        if (cannotLoadMore) return@LaunchedEffect
        snapshotFlow {
            state.layoutInfo.visibleItemsInfo
                .lastOrNull { info -> info.contentType == CARD_CONTENT_TYPE }
                ?.let { info -> positions[info.key] } ?: -1
        }.map { lastVisible -> lastVisible >= itemCount - PREFETCH_DISTANCE }
            .distinctUntilChanged()
            .filter { nearEnd -> nearEnd }
            .collect { loadMore() }
    }
    CardGrid(
        modifier = modifier,
        cardWidth = cardWidth,
        state = state,
        cacheWindow = cacheWindow,
        topPadding = topPadding,
        rowGap = rowGap,
        fixedColumns = fixedColumns,
        userScrollEnabled = placeholderRows == null,
        header = header,
    ) { columns ->
        if (placeholderRows != null) {
            items(columns * placeholderRows, contentType = { SKELETON_CONTENT_TYPE }) { skeleton() }
            return@CardGrid
        }
        items(items, key = itemKey, contentType = { CARD_CONTENT_TYPE }) { item -> itemContent(item) }
        when (more) {
            MoreResults.Available, MoreResults.Loading -> {
                val placeholders = (columns - itemCount % columns) % columns + columns
                items(placeholders, key = { index -> "more-$index" }, contentType = { SKELETON_CONTENT_TYPE }) {
                    skeleton()
                }
            }
            is MoreResults.Failed ->
                item(key = "more-error", span = { GridItemSpan(maxLineSpan) }, contentType = FOOTER_CONTENT_TYPE) {
                    SectionError(
                        message = more.error.userMessage(),
                        onRetry = onRetry,
                        modifier = Modifier.padding(top = Dimens.space2),
                    )
                }
            MoreResults.None -> Unit
        }
        footer()
    }
}

/**
 * [skeleton] placeholders with the geometry of a [PagedGrid], shown until its first page arrives: [rows] rows of them,
 * of [fixedColumns] columns where the grid has a fixed count.
 */
@Composable
fun PagedGridSkeleton(
    skeleton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: PagedGridCardWidth = PagedGridCardWidth.Games,
    rowGap: Dp = RowGap,
    fixedColumns: Int? = null,
    rows: Int = LOADING_ROWS,
    header: LazyGridScope.(sidePadding: Dp) -> Unit = {},
) {
    CardGrid(
        modifier = modifier,
        cardWidth = cardWidth,
        userScrollEnabled = false,
        topPadding = GridTopPadding,
        rowGap = rowGap,
        fixedColumns = fixedColumns,
        header = header,
    ) { columns ->
        items(columns * rows, contentType = { SKELETON_CONTENT_TYPE }) { skeleton() }
    }
}

/**
 * The grid every paged state shares, so placeholders and cards line up. It fits as many columns as the page column
 * allows and passes their count to [content]. The grid spans the whole width, so it also scrolls from the margins,
 * and insets its cards to the page column. While the keyboard is open, the last rows can still scroll clear of it.
 */
@Composable
@Suppress("LongParameterList")
internal fun CardGrid(
    modifier: Modifier,
    cardWidth: PagedGridCardWidth,
    state: LazyGridState = rememberLazyGridState(),
    cacheWindow: LazyLayoutCacheWindow = LazyGridDefaults.cacheWindow(state),
    userScrollEnabled: Boolean = true,
    topPadding: Dp = GridTopPadding,
    rowGap: Dp = RowGap,
    fixedColumns: Int? = null,
    header: LazyGridScope.(sidePadding: Dp) -> Unit = {},
    content: LazyGridScope.(columns: Int) -> Unit,
) {
    val minCardWidth = if (isLargeWindow()) cardWidth.large else cardWidth.compact
    val gutter = pageGutter()
    BoxWithConstraints(modifier = modifier.fillMaxSize().keyboardPadding()) {
        val columns = fixedColumns ?: columnsFor(pageContentWidth(maxWidth, gutter), minCardWidth)
        val sidePadding = pageSidePadding(maxWidth, gutter)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(start = sidePadding, top = topPadding, end = sidePadding, bottom = GridBottomPadding),
            horizontalArrangement = Arrangement.spacedBy(ColumnGap),
            verticalArrangement = Arrangement.spacedBy(rowGap),
            userScrollEnabled = userScrollEnabled,
            cacheWindow = cacheWindow,
        ) {
            header(sidePadding)
            content(columns)
        }
    }
}

/** How many covers of at least [minCardWidth] fit [width], counting the gap between columns. */
internal fun columnsFor(
    width: Dp,
    minCardWidth: Dp,
): Int = ((width + ColumnGap) / (minCardWidth + ColumnGap)).toInt().coerceAtLeast(1)

private const val PREVIEW_GAME_COUNT = 7
private val PreviewHeight = 640.dp

@Preview
@Composable
internal fun PagedGridPreview() {
    BraindanceTheme {
        PagedGrid(
            items = List(PREVIEW_GAME_COUNT) { index -> GameCardModel(index + 1, "Sample game ${index + 1}", "") },
            more = MoreResults.Loading,
            itemKey = GameCardModel::id,
            onLoadMore = {},
            onRetry = {},
            skeleton = { GameCardSkeleton(showTitle = true) },
            modifier = Modifier.background(background).height(PreviewHeight),
        ) { game ->
            GameCard(card = game, onClick = {}, showTitle = true)
        }
    }
}
