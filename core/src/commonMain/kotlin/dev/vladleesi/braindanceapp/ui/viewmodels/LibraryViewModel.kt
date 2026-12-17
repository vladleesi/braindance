// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.data.repository.LibrarySummary
import dev.vladleesi.braindanceapp.data.repository.ShelfEntry
import dev.vladleesi.braindanceapp.data.repository.ShelfRequest
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What a library page shows. [pager] is null on the lists overview, which shows [summary] alone. */
data class LibraryScreenState(
    val account: LibraryAccount,
    val section: LibrarySection,
    val summary: LibrarySummary?,
    /** The overview could not be read, so counts and lists are missing. */
    val summaryFailed: Boolean,
    val pager: PagerState<LibraryItem>?,
)

/**
 * One part of the library: the collection, one status of it, the wishlist, or the overview of lists. It loads the
 * overview and the first page when the signed-in account is known, and loads again when another account signs in.
 * A change to a game updates its card in place, and a card that no longer fits the view stays until the next
 * background reload ([revalidate]).
 */
class LibraryViewModel(
    val section: LibrarySection,
    private val repository: LibraryRepository,
) : ScreenViewModel() {
    private val pager: LibraryPager<ShelfEntry>? =
        shelfOf(section)?.let { shelf ->
            LibraryPager(viewModelScope, defaultSort(section), ShelfEntry::gameId) { sort, query, cursor ->
                repository.shelf(ShelfRequest(shelf.wishlist, shelf.status, sort, query, cursor))
            }
        }
    private val summaryFailed = MutableStateFlow(false)
    private var loadedFor: String? = null

    /** The last account this page was shown for, kept across a sign-out, so no input passes to the next session. */
    private var servedUser: String? = null

    /** Whether the page was shown before: a load that comes after that belongs to no show, so Back must check it. */
    private var shown = false

    /** Whether the next [revalidate] is the first show's, which follows the load that has just read everything. */
    private var justLoaded = false

    /** The revision of the memory when the page was last read, so a reload happens only after something changed. */
    private var pageRevision = 0L

    val state: StateFlow<LibraryScreenState> =
        combine(
            repository.libraryAccount(),
            repository.memory,
            summaryFailed,
            pager?.state ?: MutableStateFlow<PagerState<ShelfEntry>?>(null),
        ) { account, memory, failed, page ->
            LibraryScreenState(
                account = account,
                section = section,
                summary = memory.summary,
                summaryFailed = failed,
                pager =
                    page?.mapItems { entry ->
                        LibraryItem(
                            entry.gameId,
                            memory.games[entry.gameId]?.standing ?: entry.standing,
                            entry.facts,
                        )
                    },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, initialState())

    override fun onLoad() {
        viewModelScope.launch { repository.account.collect(::follow) }
    }

    override fun onRefresh() {
        reloadEverything(background = false)
    }

    private fun follow(account: AuthState) {
        when (account) {
            AuthState.Unknown -> Unit
            AuthState.SignedOut -> {
                loadedFor = null
                pager?.reset()
                summaryFailed.value = false
            }
            is AuthState.SignedIn ->
                if (loadedFor != account.userId) {
                    // What was typed before any account was known stays. After a session was served, nothing does: not
                    // for another account, and not for the same one signing in again, also when a screen that was
                    // away set what the session before it typed.
                    val keep = loadedFor == null && servedUser == null
                    loadedFor = account.userId
                    servedUser = account.userId
                    pager?.reset(keepInputs = keep)
                    justLoaded = !shown
                    reloadEverything(background = false)
                }
        }
    }

    /**
     * Reads the overview again, asking whether it changed, and the first page when a change was confirmed since it was
     * read. A page that is already showing stays until the new one arrives. The first show's call does nothing when
     * the load that came before it has just asked. A load that came after a show, such as a late sign-in or another
     * account, is checked by the next call.
     */
    fun revalidate() {
        val loadJustAsked = justLoaded
        justLoaded = false
        shown = true
        if (loadJustAsked) return
        if (repository.account.value !is AuthState.SignedIn) return
        reloadEverything(background = true)
    }

    private fun reloadEverything(background: Boolean) {
        if (repository.account.value !is AuthState.SignedIn) return
        viewModelScope.launch {
            val read = repository.refreshSummary()
            summaryFailed.value = read is LibraryRead.Failed
        }
        val shelfPager = pager ?: return
        val revision = repository.memory.value.revision
        if (background && revision == pageRevision) return
        pageRevision = revision
        if (background) shelfPager.reload() else shelfPager.start()
    }

    /** Makes a list, as the New list button does, or says what is wrong with the name or description. */
    fun createList(
        name: String,
        description: String,
    ): NewListResult = makeList(repository, name, description)

    fun setSort(sort: LibrarySort) {
        pager?.setSort(sort)
    }

    fun setSearch(text: String) {
        pager?.setSearch(text)
    }

    fun loadMore() {
        pager?.loadMore()
    }

    /** Loads again what failed, and reads the stored session again when it could not be read. */
    fun retry() {
        if (repository.accountUnreadable.value) repository.retryAccount()
        val failed = summaryFailed.value
        if (failed) {
            viewModelScope.launch {
                val read = repository.refreshSummary()
                summaryFailed.value = read is LibraryRead.Failed
            }
        }
        pager?.retry()
    }

    private fun initialState() =
        LibraryScreenState(
            account = repository.currentLibraryAccount(),
            section = section,
            summary = repository.memory.value.summary,
            summaryFailed = false,
            pager = null,
        )

    /** Where a section's games are read from. */
    private class Shelf(
        val wishlist: Boolean,
        val status: LibraryStatus?,
    )

    private companion object {
        fun shelfOf(section: LibrarySection): Shelf? =
            when (section) {
                LibrarySection.All -> Shelf(wishlist = false, status = null)
                LibrarySection.Playing -> Shelf(wishlist = false, status = LibraryStatus.Playing)
                LibrarySection.Completed -> Shelf(wishlist = false, status = LibraryStatus.Completed)
                LibrarySection.Backlog -> Shelf(wishlist = false, status = LibraryStatus.Backlog)
                LibrarySection.Paused -> Shelf(wishlist = false, status = LibraryStatus.Paused)
                LibrarySection.Dropped -> Shelf(wishlist = false, status = LibraryStatus.Dropped)
                LibrarySection.Wishlist -> Shelf(wishlist = true, status = null)
                LibrarySection.Lists -> null
            }

        /** The collection starts with what was added last. The wishlist starts with what releases soonest. */
        fun defaultSort(section: LibrarySection): LibrarySort =
            if (section == LibrarySection.Wishlist) LibrarySort.Release else LibrarySort.Added
    }
}
