// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.games.KnownGames
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryMemory
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ShelfEntry
import dev.vladleesi.braindanceapp.data.library.ShelfRequest
import dev.vladleesi.braindanceapp.data.library.remember
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.ui.common.PagerState
import dev.vladleesi.braindanceapp.ui.common.ScreenViewModel
import dev.vladleesi.braindanceapp.ui.common.mapItems
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/**
 * One part of the library: the collection, one status of it, the wishlist, or the overview of lists. It loads the
 * overview and the first page when the signed-in account is known, and loads again when another account signs in.
 * A change to a game updates its card in place. A card the change takes out of the view, such as Completed while the
 * view is Playing, leaves at once and the total drops with it, and Undo puts it back where it was. A game the change
 * brings into the view shows at the next background reload ([revalidate]). [zone] is the device's, asked at every
 * state, so a change of zone shows at the next one. The games it reads become [known], so their pages open with them.
 */
class LibraryViewModel(
    val section: LibrarySection,
    private val repository: LibraryRepository,
    private val known: KnownGames = KnownGames(),
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : ScreenViewModel() {
    private val shelf: Shelf? = shelfOf(section)
    private val pager: LibraryPager<ShelfEntry>? =
        shelf?.let { source ->
            LibraryPager(viewModelScope, defaultSort(section), ShelfEntry::gameId) { sort, query, cursor, shown ->
                val read = repository.shelf(ShelfRequest(source.wishlist, source.status, sort, query, cursor, shown))
                (read as? LibraryRead.Value)?.value?.items?.forEach { known.remember(it.gameId, it.facts) }
                read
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

    /** Whether the page left the screen. One that did only remembers that it is old, and reads when shown again. */
    private var hidden = false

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
                pager = page?.let { shownPage(it, memory, zone()) },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, initialState())

    private fun shownPage(
        page: PagerState<ShelfEntry>,
        memory: LibraryMemory,
        zone: TimeZone,
    ): PagerState<LibraryItem> {
        val standingOf = { entry: ShelfEntry -> memory.games[entry.gameId]?.standing ?: entry.standing }
        // Only a change since the read takes a card out: what the server sent for this shelf belongs on it.
        val fitting =
            page.items.filter { entry ->
                val standing = standingOf(entry)
                standing == entry.standing || shelf?.holds(standing) ?: true
            }
        val left = page.items.size - fitting.size
        return page
            .copy(items = fitting, total = (page.total - left).coerceAtLeast(fitting.size))
            .mapItems { entry -> entry.toItem(standingOf(entry), zone, memory.datesCurrentFrom) }
    }

    override fun onLoad() {
        viewModelScope.launch { repository.account.collect(::follow) }
        viewModelScope.launch {
            repository.onImported { if (!hidden) reloadEverything(background = true).joinAll() }
        }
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
                    summaryFailed.value = false
                    justLoaded = !shown
                    // A page that left the screen reads when it is shown again.
                    if (!hidden) reloadEverything(background = false)
                }
        }
    }

    /**
     * Reads the overview again, asking whether it changed, and the first page when the page is behind. A page that is
     * already showing stays until the new one arrives. The first show's call does nothing when the load that came
     * before it has just asked. A load that came after a show, such as a late sign-in or another account, is checked by
     * the next call.
     */
    fun revalidate() {
        hidden = false
        val loadJustAsked = justLoaded
        justLoaded = false
        shown = true
        if (loadJustAsked) return
        if (repository.account.value !is AuthState.SignedIn) return
        reloadEverything(background = true)
    }

    /** The page left the screen. [revalidate] says that it is back. */
    fun hide() {
        hidden = true
    }

    private fun reloadEverything(background: Boolean): List<Job> {
        if (repository.account.value !is AuthState.SignedIn) return emptyList()
        val shelfRead = readShelf(background)
        return listOfNotNull(readSummary(withShelf = shelfRead != null), shelfRead)
    }

    /**
     * Reads the overview. Where it tells of changes, reads the games after it when it finds the page behind, unless
     * they were asked for together with it ([withShelf]), which reads the same library.
     */
    private fun readSummary(withShelf: Boolean): Job =
        viewModelScope.launch {
            val read = repository.refreshSummary()
            summaryFailed.value = read is LibraryRead.Failed
            if (!repository.summaryTellsOfChanges) return@launch
            val revision = repository.memory.value.revision
            if (withShelf) {
                // Only an overview that answered, and that nothing overtook, says how new the games asked with it are.
                if (read is LibraryRead.Value) pageRevision = revision
            } else if (!hidden && revision != pageRevision) {
                readShelf(background = true)?.join()
            }
        }

    private fun readShelf(background: Boolean): Job? {
        val shelfPager = pager ?: return null
        val revision = repository.memory.value.revision
        val behind = background && shelfPager.active && !shelfPager.failed
        if (behind && revision == pageRevision) return null
        pageRevision = revision
        return if (behind) shelfPager.reload() else shelfPager.start()
    }

    /** Makes a list, as the New list button does, or says what is wrong with the name or description. */
    fun createList(
        name: String,
        description: String,
        isPublic: Boolean = false,
    ): NewListResult = makeList(repository, name, description, isPublic)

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
        val withShelf = pager?.retry() == true
        if (summaryFailed.value) readSummary(withShelf)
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
    ) {
        /** Whether a game that stands as [standing] belongs on this shelf. */
        fun holds(standing: GameStanding): Boolean =
            when (standing) {
                GameStanding.OnWishlist -> wishlist
                GameStanding.NotInLibrary -> false
                is GameStanding.InCollection -> !wishlist && (status == null || standing.status == status)
            }
    }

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

/**
 * Calls [read] after a batch of an import, so that a page left open reads again, and waits for it. The batches that
 * come meanwhile are read together once it is done.
 */
internal suspend fun LibraryRepository.onImported(read: suspend () -> Unit) {
    var seen = memory.value.importRevision
    memory.collect { memory ->
        if (memory.importRevision != seen) {
            seen = memory.importRevision
            read()
        }
    }
}
