// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.ui.common.PagerMore
import dev.vladleesi.braindanceapp.ui.common.PagerPhase
import dev.vladleesi.braindanceapp.ui.common.PagerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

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
    private val fetch: suspend (
        sort: LibrarySort,
        query: String?,
        cursor: String?,
        shown: Int,
    ) -> LibraryRead<LibraryPage<T>>,
) {
    private val defaultSort = initialSort
    private val mutableState = MutableStateFlow(emptyState(initialSort))
    val state: StateFlow<PagerState<T>> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var nextCursor: String? = null

    /** The sort and search of the games that show. */
    private var shownFor: Pair<LibrarySort, String?>? = null

    /** Grows with every request, so that only the newest one's answer is used. */
    private var requests = 0

    /** Whether a first page is being read. The next page of the old sort or search must not be asked meanwhile. */
    private var firstPageRunning = false

    /**
     * Whether the page may read. It does from [start] until [reset], so a sort or search set while no account is
     * known only changes what the page will ask for, and reads nothing.
     */
    var active = false
        private set
    private val current: PagerState<T> get() = mutableState.value

    /** Whether the last read of the first page failed, so what shows may be old, or nothing. */
    val failed: Boolean get() = current.reloadFailed || current.phase is PagerPhase.Failed

    /** Loads the first page, with nothing on screen yet, unless there is something to keep showing. */
    fun start(): Job {
        active = true
        if (current.items.isEmpty()) mutableState.update { it.copy(phase = PagerPhase.Loading) }
        return loadFirstPage()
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
                delay(SEARCH_DEBOUNCE)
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
                val read = fetch(sort, query, cursor, 0)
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

    /** Loads again what failed: the first page, or the next one. Says whether it asked for the first. */
    fun retry(): Boolean {
        when {
            current.phase is PagerPhase.Failed -> start()
            current.more is PagerMore.Failed -> {
                mutableState.update { it.copy(more = PagerMore.Available) }
                loadMore()
                return false
            }
            current.reloadFailed -> loadFirstPage()
            else -> return false
        }
        return true
    }

    /** Loads the first page again behind what is shown, so a failure keeps the page and says so. */
    fun reload(): Job = loadFirstPage()

    private fun loadFirstPage(): Job {
        loadJob?.cancel()
        // A next page that was running is cancelled with it, so the button offers it again.
        if (current.more == PagerMore.Loading) mutableState.update { it.copy(more = PagerMore.Available) }
        firstPageRunning = true
        val request = ++requests
        return scope.launch { runFirstPage(request) }.also { loadJob = it }
    }

    private suspend fun runFirstPage(request: Int) {
        val sort = current.sort
        val query = current.query
        val showingNothing = current.items.isEmpty()
        // A read behind the games of this sort and search asks for as many, so that the player's place stays.
        val shown = if (shownFor == sort to query) current.items.size else 0
        mutableState.update { it.copy(reloading = !showingNothing, reloadFailed = false) }
        val read = fetch(sort, query, null, shown)
        if (request != requests) return
        firstPageRunning = false
        when (read) {
            is LibraryRead.Value -> {
                nextCursor = read.value.nextCursor
                shownFor = sort to query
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
        val SEARCH_DEBOUNCE = 300.milliseconds
    }
}
