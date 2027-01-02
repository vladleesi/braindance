// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.compilation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.ShareTarget
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.discover_popular_all_time
import dev.vladleesi.braindanceapp.resources.home_screen_popular_latest_giveaways
import dev.vladleesi.braindanceapp.resources.home_screen_popular_most_anticipated
import dev.vladleesi.braindanceapp.resources.home_screen_popular_right_now
import dev.vladleesi.braindanceapp.resources.list_free_right_now
import dev.vladleesi.braindanceapp.resources.list_games_unit
import dev.vladleesi.braindanceapp.ui.common.GameCardLabel
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.MoreResults
import dev.vladleesi.braindanceapp.ui.common.PagedListState
import dev.vladleesi.braindanceapp.ui.common.PagedListViewModel
import dev.vladleesi.braindanceapp.ui.components.CountText
import dev.vladleesi.braindanceapp.ui.components.GameCard
import dev.vladleesi.braindanceapp.ui.components.GameCardSkeleton
import dev.vladleesi.braindanceapp.ui.components.PageAbove
import dev.vladleesi.braindanceapp.ui.components.PageHead
import dev.vladleesi.braindanceapp.ui.components.PagedGrid
import dev.vladleesi.braindanceapp.ui.components.PagedGridCardWidth
import dev.vladleesi.braindanceapp.ui.components.PagedGridSkeleton
import dev.vladleesi.braindanceapp.ui.components.SectionEmpty
import dev.vladleesi.braindanceapp.ui.components.SectionError
import dev.vladleesi.braindanceapp.ui.components.ShareButton
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.TopAppBar
import dev.vladleesi.braindanceapp.ui.components.TopBarLayout
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.pagedGridMessage
import dev.vladleesi.braindanceapp.ui.components.rememberTabAbove
import dev.vladleesi.braindanceapp.ui.components.userMessage
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayCard
import dev.vladleesi.braindanceapp.ui.giveaways.GiveawayCardSkeleton
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.productType
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Titles tell games apart, and a narrow card cuts one line after a few words, so the lists show two. */
private const val TITLE_LINES = 2
private const val HEAD_KEY = "page-head"
private val GameRowGap = 20.dp
private val GiveawayRowGap = 28.dp

/** The full list behind a Home section's See All action, loading further pages as it scrolls. */
@Composable
fun CompilationScreen(
    compilation: Compilation,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalNavigator.current
    val onBack = { navigator.goBack() }
    val above = rememberTabAbove()
    val onGameClick = { id: Int -> navigator.navigate(GameDetailsRoute(id)) }
    when (compilation) {
        Compilation.Popular ->
            GameCompilation(
                compilation = compilation,
                title = stringResource(Res.string.home_screen_popular_right_now),
                viewModel = koinViewModel<PopularGamesViewModel>(),
                onBack = onBack,
                onGameClick = onGameClick,
                above = above,
                modifier = modifier,
            )
        Compilation.Anticipated ->
            GameCompilation(
                compilation = compilation,
                title = stringResource(Res.string.home_screen_popular_most_anticipated),
                viewModel = koinViewModel<AnticipatedGamesViewModel>(),
                onBack = onBack,
                onGameClick = onGameClick,
                above = above,
                modifier = modifier,
            )
        Compilation.AllTime ->
            GameCompilation(
                compilation = compilation,
                title = stringResource(Res.string.discover_popular_all_time),
                viewModel = koinViewModel<AllTimeGamesViewModel>(),
                onBack = onBack,
                onGameClick = onGameClick,
                above = above,
                modifier = modifier,
            )
        Compilation.Giveaways -> {
            val viewModel = koinViewModel<GiveawaysListViewModel>()
            LaunchedEffect(viewModel) { viewModel.load() }
            val state by viewModel.state.collectAsStateWithLifecycle()
            val title = stringResource(Res.string.home_screen_popular_latest_giveaways)
            CompilationContent(
                title = title,
                state = state,
                onBack = onBack,
                onLoadMore = viewModel::loadMore,
                onRetry = viewModel::retry,
                itemKey = { giveaway -> giveaway.id },
                cardWidth = PagedGridCardWidth.Giveaways,
                skeleton = { GiveawayCardSkeleton() },
                modifier = modifier,
                above = above,
                countWord = { stringResource(Res.string.list_free_right_now) },
                rowGap = GiveawayRowGap,
                shareTarget = ShareTarget.CompilationList(compilation, name = title),
            ) { _, giveaway ->
                GiveawayCard(item = giveaway, onClick = { id -> navigator.navigate(GiveawayDetailsRoute(id)) })
            }
        }
    }
}

@Suppress("LongParameterList")
@Composable
internal fun GameCompilation(
    compilation: Compilation,
    title: String,
    viewModel: PagedListViewModel<GameCardModel>,
    onBack: () -> Unit,
    onGameClick: (id: Int) -> Unit,
    modifier: Modifier,
    above: PageAbove? = null,
) {
    // Loads only on first navigation; returning from a game keeps the loaded pages and the scroll position.
    LaunchedEffect(viewModel) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    CompilationContent(
        title = title,
        state = state,
        onBack = onBack,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::retry,
        itemKey = GameCardModel::id,
        cardWidth = PagedGridCardWidth.Games,
        skeleton = { GameCardSkeleton(showTitle = true, titleLines = TITLE_LINES) },
        modifier = modifier,
        above = above,
        countWord = { count -> pluralStringResource(Res.plurals.list_games_unit, count) },
        shareTarget = ShareTarget.CompilationList(compilation, name = title),
    ) { index, game ->
        GameCard(
            card = game,
            onClick = onGameClick,
            showTitle = true,
            titleLines = TITLE_LINES,
            // Popular of all time lists its games without their places.
            rank = if (compilation == Compilation.AllTime) null else index + 1,
        )
    }
}

/**
 * A titled list screen with a back button for any [PagedListState]: placeholders while the first page loads, then a
 * [PagedGrid] of [itemContent] cards, or a message when the list is empty or failed. The grid's scroll position is
 * kept across state changes and restored when the screen returns. With [shareTarget], the top bar shares a link to the
 * list. The page [above] leads the list, with the list's count and its [countWord] once every item has loaded, so the
 * count is always the total. [itemContent] gets each item's place in the list, from 0.
 */
@Suppress("LongParameterList")
@Composable
internal fun <T> CompilationContent(
    title: String,
    state: PagedListState<T>,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    itemKey: (T) -> Any,
    cardWidth: PagedGridCardWidth,
    skeleton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    above: PageAbove? = null,
    countWord: (@Composable (count: Int) -> String)? = null,
    rowGap: Dp = GameRowGap,
    shareTarget: ShareTarget? = null,
    itemContent: @Composable (index: Int, T) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val loaded = state as? PagedListState.Loaded
    val positions =
        remember(loaded?.items) {
            loaded?.items.orEmpty().withIndex().associate {
                itemKey(it.value) to
                    it.index
            }
        }
    val total = loaded?.takeIf { it.more == MoreResults.None }?.items?.size
    val head: LazyGridScope.(Dp) -> Unit = {
        if (above != null) {
            item(key = HEAD_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = HEAD_KEY) {
                PageHead(
                    above = above,
                    note = if (total != null && countWord != null) countNote(total, countWord) else null,
                    modifier = Modifier.padding(bottom = Dimens.space2),
                )
            }
        }
    }
    TopBarLayout(
        bar = {
            Column {
                SpacerStatusBarInsets()
                TopAppBar(
                    title = title,
                    titleStyle = productType.h2Mobile,
                    showBackButton = true,
                    onBackButtonPressed = onBack,
                    actions =
                        if (shareTarget != null) {
                            { ShareButton(target = shareTarget) }
                        } else {
                            null
                        },
                )
            }
        },
        modifier = modifier,
    ) {
        when (state) {
            PagedListState.Loading ->
                PagedGridSkeleton(skeleton = skeleton, cardWidth = cardWidth, rowGap = rowGap, header = head)
            is PagedListState.Loaded ->
                PagedGrid(
                    items = state.items,
                    more = state.more,
                    itemKey = itemKey,
                    onLoadMore = onLoadMore,
                    onRetry = onRetry,
                    skeleton = skeleton,
                    state = gridState,
                    cardWidth = cardWidth,
                    rowGap = rowGap,
                    header = head,
                    itemContent = { item -> itemContent(positions[itemKey(item)] ?: 0, item) },
                )
            PagedListState.Empty ->
                SectionEmpty(modifier = Modifier.pagedGridMessage(pageGutter()))
            is PagedListState.Error ->
                SectionError(
                    message = state.error.userMessage(),
                    onRetry = onRetry,
                    modifier = Modifier.pagedGridMessage(pageGutter()),
                )
        }
    }
}

/** The count under the page's head, such as "33 games". */
private fun countNote(
    total: Int,
    word: @Composable (count: Int) -> String,
): @Composable () -> Unit = { CountText(count = total.toString(), word = word(total)) }

private val PreviewHeight = 640.dp

@Preview
@Composable
internal fun CompilationContentPreview() {
    BraindanceTheme {
        CompilationContent(
            title = "Popular Right Now",
            state =
                PagedListState.Loaded(
                    items =
                        listOf(
                            GameCardModel(1, "Sample game", "", GameCardLabel.NewRelease),
                            GameCardModel(2, "Another game", "", GameCardLabel.Showcased),
                        ),
                    more = MoreResults.Available,
                ),
            onBack = {},
            onLoadMore = {},
            onRetry = {},
            itemKey = GameCardModel::id,
            cardWidth = PagedGridCardWidth.Games,
            skeleton = { GameCardSkeleton(showTitle = true, titleLines = TITLE_LINES) },
            modifier = Modifier.background(background).height(PreviewHeight),
            shareTarget = ShareTarget.CompilationList(Compilation.Popular, name = "Popular Right Now"),
            above = PageAbove("Home", open = {}),
        ) { index, game ->
            GameCard(card = game, onClick = {}, showTitle = true, titleLines = TITLE_LINES, rank = index + 1)
        }
    }
}

@Preview
@Composable
internal fun CompilationErrorPreview() {
    BraindanceTheme {
        CompilationContent<GameCardModel>(
            title = "Most Anticipated",
            state = PagedListState.Error(DataError.Network),
            onBack = {},
            onLoadMore = {},
            onRetry = {},
            itemKey = GameCardModel::id,
            cardWidth = PagedGridCardWidth.Games,
            skeleton = {},
            modifier = Modifier.background(background).height(PreviewHeight),
        ) { _, _ -> }
    }
}
