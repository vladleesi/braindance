// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.data.repository.LibrarySummary
import dev.vladleesi.braindanceapp.data.repository.ListEntry
import dev.vladleesi.braindanceapp.data.repository.ListHeader
import dev.vladleesi.braindanceapp.data.repository.ListRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Why a list's name or description was not accepted. */
enum class ListFormProblem {
    /** The name is empty, longer than 60 characters, or has control characters. */
    Name,

    /** The description is longer than 300 characters or has control characters other than line breaks and tabs. */
    Description,

    /** The player already has as many lists as they can. */
    AtLimit,

    /** There is nothing to save it to, such as after the list was deleted. */
    NotAvailable,
}

/** What a list's page shows. */
data class LibraryListState(
    val account: LibraryAccount,
    val listId: String,
    /** The list as the memory has it, with an edit still being saved, or as its first page read it. */
    val header: ListHeader?,
    /** The overview, for the side column and the limits. */
    val summary: LibrarySummary?,
    /** The list is unknown, deleted, or another account's, which all look the same. */
    val notFound: Boolean,
    val pager: PagerState<LibraryItem>,
)

/**
 * One of the player's lists: its header and games, with edit and delete. The list may be one the player made a moment
 * ago, whose first read waits for it to exist on the server.
 */
class LibraryListViewModel(
    val listId: String,
    private val repository: LibraryRepository,
) : ScreenViewModel() {
    private val firstHeader = MutableStateFlow<ListHeader?>(null)
    private val readNotFound = MutableStateFlow(false)
    private val pager =
        LibraryPager(viewModelScope, LibrarySort.Added, ListEntry::gameId) { sort, query, cursor ->
            when (val read = repository.listGames(ListRequest(listId, sort, query, cursor))) {
                is LibraryRead.Value -> {
                    firstHeader.value = read.value.header ?: firstHeader.value
                    LibraryRead.Value(read.value.page)
                }
                is LibraryRead.Failed -> {
                    if (read.failure == LibraryReadFailure.NotFound) readNotFound.value = true
                    read
                }
                LibraryRead.Dropped -> LibraryRead.Dropped
            }
        }
    private var loadedFor: String? = null

    /** The last account this page was shown for, kept across a sign-out, so no input passes to the next session. */
    private var servedUser: String? = null

    /** Whether the list was shown before: a load that comes after that belongs to no show, so Back must check it. */
    private var shown = false

    /** Whether the next [revalidate] is the first show's, which follows the load that has just read everything. */
    private var justLoaded = false
    private var pageRevision = 0L

    val state: StateFlow<LibraryListState> =
        combine(repository.libraryAccount(), repository.memory, firstHeader, readNotFound, pager.state) {
            account,
            memory,
            first,
            notFound,
            page,
            ->
            val listed = memory.summary?.lists?.firstOrNull { it.id == listId }
            LibraryListState(
                account = account,
                listId = listId,
                header = listed?.let { ListHeader(it.id, it.name, it.description, it.gameCount) } ?: first,
                summary = memory.summary,
                // The overview is newer than the first read: a list missing from it is gone, such as one just deleted.
                notFound = notFound || (memory.summary != null && listed == null),
                pager =
                    page.mapItems { entry ->
                        LibraryItem(entry.gameId, memory.games[entry.gameId]?.standing ?: entry.standing, entry.facts)
                    },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, initialState())

    override fun onLoad() {
        viewModelScope.launch { repository.account.collect(::follow) }
    }

    override fun onRefresh() {
        loadAll(background = false)
    }

    private fun follow(account: AuthState) {
        when (account) {
            AuthState.Unknown -> Unit
            AuthState.SignedOut -> {
                loadedFor = null
                reset()
            }
            is AuthState.SignedIn ->
                if (loadedFor != account.userId) {
                    // What was typed before any account was known stays. After a session was served, nothing does: not
                    // for another account, and not for the same one signing in again, also when a screen that was
                    // away set what the session before it typed.
                    val keep = loadedFor == null && servedUser == null
                    loadedFor = account.userId
                    servedUser = account.userId
                    reset(keepInputs = keep)
                    justLoaded = !shown
                    loadAll(background = false)
                }
        }
    }

    private fun reset(keepInputs: Boolean = false) {
        pager.reset(keepInputs)
        firstHeader.value = null
        readNotFound.value = false
    }

    /**
     * Reads the overview and, when something changed since the page was read, its first page behind what shows. The
     * first show's call does nothing when the load that came before it has just asked. A load that came after a show,
     * such as a late sign-in or another account, is checked by the next call.
     */
    fun revalidate() {
        val loadJustAsked = justLoaded
        justLoaded = false
        shown = true
        if (loadJustAsked) return
        if (repository.account.value !is AuthState.SignedIn) return
        loadAll(background = true)
    }

    private fun loadAll(background: Boolean) {
        if (repository.account.value !is AuthState.SignedIn) return
        viewModelScope.launch { repository.refreshSummary() }
        val revision = repository.memory.value.revision
        if (background && revision == pageRevision) return
        pageRevision = revision
        if (background) pager.reload() else pager.start()
    }

    /** Makes a list, as the New list button does, or says what is wrong with the name or description. */
    fun createList(
        name: String,
        description: String,
    ): NewListResult = makeList(repository, name, description)

    fun setSort(sort: LibrarySort) = pager.setSort(sort)

    fun setSearch(text: String) = pager.setSearch(text)

    fun loadMore() = pager.loadMore()

    /** Loads again what failed, and reads the stored session again when it could not be read. */
    fun retry() {
        if (repository.accountUnreadable.value) repository.retryAccount()
        pager.retry()
    }

    /**
     * Saves a new name and description, or says what is wrong, sending nothing then. A list the overview no longer
     * holds, as it is now, cannot be saved to. The problems come in this order: nothing to save to, the name, the
     * description.
     */
    fun edit(
        name: String,
        description: String,
    ): ListFormProblem? {
        if (!repository.hasList(listId)) return ListFormProblem.NotAvailable
        val cleanName = LibraryRules.cleanName(name) ?: return ListFormProblem.Name
        val cleanDescription = LibraryRules.cleanDescription(description) ?: return ListFormProblem.Description
        repository.editList(listId, cleanName, cleanDescription.ifEmpty { null })
        return null
    }

    /**
     * Deletes the list for good. The screen asks first. Returns whether the delete was sent: it is not when the
     * overview no longer holds the list, as it is now.
     */
    fun delete(): Boolean {
        if (!repository.hasList(listId)) return false
        repository.deleteList(listId)
        return true
    }

    private fun initialState() =
        LibraryListState(
            account = repository.currentLibraryAccount(),
            listId = listId,
            header = null,
            summary = repository.memory.value.summary,
            notFound = false,
            pager = pager.state.value.mapItems { LibraryItem(it.gameId, it.standing, it.facts) },
        )
}
