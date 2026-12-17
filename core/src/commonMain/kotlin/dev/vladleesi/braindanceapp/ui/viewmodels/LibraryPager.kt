// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.repository.LibraryPage
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the page of a shelf or a list is doing. */
sealed interface PagerPhase {
    /** The first page is on its way and there is nothing to show yet. */
    data object Loading : PagerPhase

    data object Ready : PagerPhase

    /** The first page could not be read, and there is nothing to show. */
    data class Failed(
        val failure: LibraryReadFailure,
    ) : PagerPhase
}

/** Whether more of the page's games follow the loaded ones. */
sealed interface PagerMore {
    data object None : PagerMore

    data object Available : PagerMore

    data object Loading : PagerMore

    data class Failed(
        val failure: LibraryReadFailure,
    ) : PagerMore
}

/**
 * The loaded games of a shelf or list with the sort and search that produced them. [items] keeps showing while a new
 * sort or search loads ([reloading]), and while a background reload runs or has failed ([reloadFailed]).
 */
data class PagerState<T>(
    val sort: LibrarySort,
    /** What the search field holds, as typed. */
    val searchText: String,
    /** The cleaned search that [items] answer, or null for none. */
    val query: String?,
    val phase: PagerPhase,
    val items: List<T>,
    val total: Int,
    val more: PagerMore,
    val reloading: Boolean,
    val reloadFailed: Boolean,
)

/** The same state with each item turned into another by [transform]. */
internal fun <T, R> PagerState<T>.mapItems(transform: (T) -> R): PagerState<R> =
    PagerState(sort, searchText, query, phase, items.map(transform), total, more, reloading, reloadFailed)

/**
 * Loads a shelf or a list page by page. A newer request cancels the one running, and an answer that is no longer the
 * newest is dropped, so a slow answer never replaces what was asked for later. A typed search waits [SEARCH_DEBOUNCE]
 * after the last keystroke. A change of sort or search keeps the loaded items on screen until the new first page
 * arrives.
 *
 * All state is confined to [scope]'s one thread, the main thread.
 */
internal class LibraryPager<T>(
    private val scope: CoroutineScope,
    initialSort: LibrarySort,
    private val itemId: (T) -> Any,
    private val fetch: suspend (sort: LibrarySort, query: String?, cursor: String?) -> LibraryRead<LibraryPage<T>>,
) {
    private val defaultSort = initialSort
    private val mutableState = MutableStateFlow(emptyState(initialSort))
    val state: StateFlow<PagerState<T>> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var nextCursor: String? = null

    /** Grows with every request, so that only the newest one's answer is used. */
    private var requests = 0

    /** Whether a first page is being read. The next page of the old sort or search must not be asked meanwhile. */
    private var firstPageRunning = false

    /**
     * Whether the page may read. It does from [start] until [reset], so a sort or search set while no account is
     * known only changes what the page will ask for, and reads nothing.
     */
    private var active = false
    private val current: PagerState<T> get() = mutableState.value

    /** Loads the first page, with nothing on screen yet, unless there is something to keep showing. */
    fun start() {
        active = true
        if (current.items.isEmpty()) mutableState.update { it.copy(phase = PagerPhase.Loading) }
        loadFirstPage()
    }

    /**
     * Forgets everything loaded, such as when another account signs in, and the sort and search too, so the next
     * account starts clean. With [keepInputs], the sort and search the player set before any account was known stay.
     */
    fun reset(keepInputs: Boolean = false) {
        loadJob?.cancel()
        searchJob?.cancel()
        requests += 1
        firstPageRunning = false
        active = false
        nextCursor = null
        val kept = current
        mutableState.value =
            if (keepInputs) {
                emptyState(
                    kept.sort,
                ).copy(searchText = kept.searchText, query = LibraryRules.cleanSearch(kept.searchText))
            } else {
                emptyState(defaultSort)
            }
    }

    fun setSort(sort: LibrarySort) {
        if (sort == current.sort) return
        mutableState.update { it.copy(sort = sort) }
        if (active) loadFirstPage()
    }

    /** Follows the search field: the search starts after a pause in typing. */
    fun setSearch(text: String) {
        mutableState.update { it.copy(searchText = text) }
        val query = LibraryRules.cleanSearch(text)
        searchJob?.cancel()
        if (!active) {
            mutableState.update { it.copy(query = query) }
            return
        }
        if (query == current.query) return
        searchJob =
            scope.launch {
                delay(SEARCH_DEBOUNCE_MILLIS)
                mutableState.update { it.copy(query = query) }
                loadFirstPage()
            }
    }

    fun loadMore() {
        val cursor = nextCursor
        if (firstPageRunning || current.more != PagerMore.Available || cursor == null) return
        mutableState.update { it.copy(more = PagerMore.Loading) }
        val sort = current.sort
        val query = current.query
        loadJob?.cancel()
        val request = ++requests
        loadJob =
            scope.launch {
                val read = fetch(sort, query, cursor)
                if (request != requests) return@launch
                when (read) {
                    is LibraryRead.Value -> {
                        nextCursor = read.value.nextCursor
                        mutableState.update { it.append(read.value) }
                    }
                    is LibraryRead.Failed -> mutableState.update { it.copy(more = PagerMore.Failed(read.failure)) }
                    LibraryRead.Dropped -> Unit
                }
            }
    }

    /** Loads again what failed: the first page, or the next one. */
    fun retry() {
        when {
            current.phase is PagerPhase.Failed -> start()
            current.more is PagerMore.Failed -> {
                mutableState.update { it.copy(more = PagerMore.Available) }
                loadMore()
            }
            current.reloadFailed -> loadFirstPage()
        }
    }

    /** Loads the first page again behind what is shown, so a failure keeps the page and says so. */
    fun reload() = loadFirstPage()

    private fun loadFirstPage() {
        loadJob?.cancel()
        // A next page that was running is cancelled with it, so the button offers it again.
        if (current.more == PagerMore.Loading) mutableState.update { it.copy(more = PagerMore.Available) }
        firstPageRunning = true
        val request = ++requests
        loadJob = scope.launch { runFirstPage(request) }
    }

    private suspend fun runFirstPage(request: Int) {
        val sort = current.sort
        val query = current.query
        val showingNothing = current.items.isEmpty()
        mutableState.update { it.copy(reloading = !showingNothing, reloadFailed = false) }
        val read = fetch(sort, query, null)
        if (request != requests) return
        firstPageRunning = false
        when (read) {
            is LibraryRead.Value -> {
                nextCursor = read.value.nextCursor
                mutableState.update { it.replaceWith(read.value) }
            }
            is LibraryRead.Failed ->
                mutableState.update {
                    if (it.items.isEmpty() || it.phase is PagerPhase.Loading) {
                        it.copy(phase = PagerPhase.Failed(read.failure), reloading = false)
                    } else {
                        it.copy(reloading = false, reloadFailed = true)
                    }
                }
            LibraryRead.Dropped -> mutableState.update { it.copy(reloading = false) }
        }
    }

    private fun PagerState<T>.replaceWith(page: LibraryPage<T>): PagerState<T> =
        copy(
            phase = PagerPhase.Ready,
            items = page.items.distinctBy(itemId),
            total = page.total,
            more = if (page.nextCursor == null) PagerMore.None else PagerMore.Available,
            reloading = false,
            reloadFailed = false,
        )

    private fun PagerState<T>.append(page: LibraryPage<T>): PagerState<T> =
        copy(
            items = (items + page.items).distinctBy(itemId),
            total = page.total,
            more = if (page.nextCursor == null) PagerMore.None else PagerMore.Available,
        )

    private fun emptyState(sort: LibrarySort) =
        PagerState<T>(
            sort = sort,
            searchText = "",
            query = null,
            phase = PagerPhase.Loading,
            items = emptyList(),
            total = 0,
            more = PagerMore.None,
            reloading = false,
            reloadFailed = false,
        )

    companion object {
        /** How long a search waits for another keystroke. */
        const val SEARCH_DEBOUNCE_MILLIS = 300L
    }
}
