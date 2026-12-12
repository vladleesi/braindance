// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.repository.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.repository.HomeRepo
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.ui.components.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.AllTimeGamesViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.AnticipatedGamesViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GiveawaysListViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.MoreResults
import dev.vladleesi.braindanceapp.ui.viewmodels.PagedListState
import dev.vladleesi.braindanceapp.ui.viewmodels.PagedListViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.PopularGamesViewModel
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlin.js.JsExport

/**
 * A full list. [games] holds the cards of the game lists, such as Popular and Popular of all time, and [giveaways]
 * the giveaways; the other is empty. [complete] is true when every item is loaded, which is when a total can be shown.
 */
@JsExport
class ListView internal constructor(
    val kind: ListKind,
    state: PagedListState<*>,
    context: ViewContext,
) {
    val phase: LoadStatus =
        when (state) {
            PagedListState.Loading -> LoadStatus.Loading
            is PagedListState.Loaded<*> -> LoadStatus.Ready
            PagedListState.Empty -> LoadStatus.Empty
            is PagedListState.Error -> LoadStatus.Failed
        }
    val games: Array<GameCard> =
        state
            .items()
            .filterIsInstance<GameCardModel>()
            .map(GameCardModel::toCard)
            .toTypedArray()
    val giveaways: Array<GiveawayCard> =
        state
            .items()
            .filterIsInstance<GiveawayItemModel>()
            .map(context::giveawayCard)
            .toTypedArray()
    val more: MoreKind = state.moreResults().toKind()
    val moreError: ErrorKind? = state.moreResults().errorKind()
    val error: ErrorKind? = (state as? PagedListState.Error)?.error?.toKind()
    val complete: Boolean =
        (state is PagedListState.Loaded<*> && state.more == MoreResults.None) || state == PagedListState.Empty
    val loadedCount: Int = state.items().size
    val loadedCountText: String = loadedCount.withThousandsSeparators()
    val shareUrl: String? = context.shareUrl(AppPage.List(kind.compilation()))
}

private fun PagedListState<*>.items(): List<Any?> = (this as? PagedListState.Loaded<*>)?.items.orEmpty()

private fun PagedListState<*>.moreResults(): MoreResults = (this as? PagedListState.Loaded<*>)?.more ?: MoreResults.None

/** The full list behind a Home section, loaded page by page. */
@JsExport
class ListScreen internal constructor(
    private val kind: ListKind,
    homeRepo: HomeRepo,
    gamerPowerRepo: GamerPowerRepo,
    private val context: ViewContext,
) {
    private val scope = HolderScope()
    private val viewModel: PagedListViewModel<*> =
        when (kind) {
            ListKind.Popular -> scope.viewModel("popular") { PopularGamesViewModel(homeRepo) }
            ListKind.Anticipated -> scope.viewModel("anticipated") { AnticipatedGamesViewModel(homeRepo) }
            ListKind.Giveaways -> scope.viewModel("giveaways") { GiveawaysListViewModel(gamerPowerRepo) }
            ListKind.AllTime -> scope.viewModel("all-time") { AllTimeGamesViewModel(homeRepo) }
        }
    private val view = DerivedView(viewModel.state.value, ::toView)

    val state: Observable<ListView> = view.observable

    init {
        viewModel.load()
        view.follow(viewModel.viewModelScope, viewModel.state)
    }

    /** Loads the next page when more items are available and none is loading. */
    fun loadMore() {
        if (!scope.disposed) viewModel.loadMore()
    }

    /** Loads again what failed: the first page, or the next page below the loaded items. */
    fun retry() {
        if (!scope.disposed) viewModel.retry()
    }

    fun dispose() = scope.dispose()

    private fun toView(state: PagedListState<*>): ListView = ListView(kind, state, context)
}
