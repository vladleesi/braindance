// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.MoreResults
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
import dev.vladleesi.braindanceapp.ui.search.SearchState
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlin.js.JsExport

/** Where a search stands. Every phase but [Idle] belongs to one query. */
@JsExport
enum class SearchPhase {
    /** Nothing to search: Discover shows its own rows. */
    Idle,

    /** The first results are loading, with nothing to show yet. */
    Loading,
    Results,

    /** The search matched no games. */
    Empty,

    /** The first results failed to load. */
    Failed,
}

/**
 * The search field's [text] and what it found. [query] is the normalized search the results belong to. [more] says
 * whether further results follow, with [moreError] when loading them failed. [complete] is true when every result is
 * loaded, which is when a total can be shown.
 */
@JsExport
class SearchView internal constructor(
    val text: String,
    state: SearchState,
) {
    val phase: SearchPhase =
        when (state) {
            SearchState.Idle -> SearchPhase.Idle
            is SearchState.Loading -> SearchPhase.Loading
            is SearchState.Results -> SearchPhase.Results
            is SearchState.Empty -> SearchPhase.Empty
            is SearchState.Error -> SearchPhase.Failed
        }
    val query: String? =
        when (state) {
            SearchState.Idle -> null
            is SearchState.Loading -> state.query
            is SearchState.Results -> state.query
            is SearchState.Empty -> state.query
            is SearchState.Error -> state.query
        }
    val games: Array<GameCard> =
        (state as? SearchState.Results)
            ?.games
            .orEmpty()
            .map(GameCardModel::toCard)
            .toTypedArray()
    val more: MoreKind = state.moreResults().toKind()
    val moreError: ErrorKind? = state.moreResults().errorKind()
    val error: ErrorKind? = (state as? SearchState.Error)?.error?.toKind()
    val complete: Boolean =
        (state is SearchState.Results && state.more == MoreResults.None) || state is SearchState.Empty
    val loadedCount: Int = games.size
    val loadedCountText: String = games.size.withThousandsSeparators()
}

private fun SearchState.moreResults(): MoreResults = (this as? SearchState.Results)?.more ?: MoreResults.None

/**
 * A search field and its results, for the one that the header and Discover share and for the import's own. Typing
 * searches after a pause, a newer query always wins over an older response, and recent searches come back at once.
 */
@JsExport
class SearchHolder internal constructor(
    createViewModel: () -> GameSearchViewModel,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("search", createViewModel)
    private val text = MutableStateFlow("")
    private val view = DerivedView(text.value to viewModel.state.value, ::toView)

    val state: Observable<SearchView> = view.observable

    /** The longest text the field keeps. A search uses at most its first 64 characters after normalizing. */
    val maxLength: Int = MAX_SEARCH_TEXT_LENGTH

    init {
        view.follow(viewModel.viewModelScope, combine(text, viewModel.state, ::Pair))
    }

    /** Follows the field: searches after a pause in typing, and returns to idle for text too short to search. */
    fun setText(value: String) {
        val kept = value.take(MAX_SEARCH_TEXT_LENGTH)
        text.value = kept
        viewModel.onQueryChange(kept)
    }

    /** Searches the current text at once, as Enter does, and loads a failed search again. */
    fun submit() = viewModel.onSearch(text.value)

    /** Empties the field and what it found at once, so that whoever is told of something else next sees neither. */
    fun clear() {
        setText("")
        view.publish(text.value to viewModel.state.value)
    }

    /** Loads the next results when more are available and none are loading. */
    fun loadMore() = viewModel.loadMore()

    /** Loads again what failed: the first results, or the next ones below the loaded results. */
    fun retry() = viewModel.retry()

    internal fun dispose() = scope.dispose()

    private fun toView(inputs: Pair<String, SearchState>): SearchView = SearchView(inputs.first, inputs.second)

    private companion object {
        // Room for spaces and punctuation around the 64 characters a search keeps.
        const val MAX_SEARCH_TEXT_LENGTH = 128
    }
}
