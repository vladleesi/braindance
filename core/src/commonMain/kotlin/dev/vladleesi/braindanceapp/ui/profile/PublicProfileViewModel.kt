// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.profile.OwnProfile
import dev.vladleesi.braindanceapp.data.profile.ProfileGame
import dev.vladleesi.braindanceapp.data.profile.ProfileList
import dev.vladleesi.braindanceapp.data.profile.ProfileOverview
import dev.vladleesi.braindanceapp.data.profile.ProfileProblem
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileResult
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.ui.common.PagerState
import dev.vladleesi.braindanceapp.ui.common.ScreenViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryPager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Someone's public profile with its tabs, or one of its lists. The overview, which gives the header and the tab counts,
 * is read once, together with the part that opens first. [show] switches the tab: each one is read the first time it
 * shows, and the header and what the other tabs loaded stay. A tab that is not found reads the overview again, since
 * the profile may have been turned off meanwhile. Nothing is kept after the page: another person's profile never
 * reaches storage, and a page that opens again reads again.
 *
 * Other people's pages read with no sign-in. When the player is signed in it also reads their own settings, which says
 * whether this is their own profile (Edit profile, the Public tag) and lets a private one show its notice instead of
 * "not available". A failure of that read leaves the page as any visitor sees it.
 */
class PublicProfileViewModel(
    val handle: String,
    firstTab: UserSection,
    val listId: String?,
    private val profiles: ProfileRepository,
    private val auth: AuthRepository,
) : ScreenViewModel() {
    private val overview = MutableStateFlow<OverviewRead>(OverviewRead.Loading)
    private val mine = MutableStateFlow<MineRead>(MineRead.NotRead)
    private val status = MutableStateFlow<LibraryStatus?>(null)
    private val tab = MutableStateFlow(firstTab)
    private val startedTabs = mutableSetOf<UserSection>()
    private val openList = MutableStateFlow<OpenList>(if (listId == null) OpenList.None else OpenList.Loading)
    private var openedId: String? = null

    // The list went back to its first page after a refused cursor, and no later page has answered since.
    private var startedOver = false
    private var mineUser: String? = null
    private var mineJob: Job? = null
    private var overviewJob: Job? = null

    private val games =
        LibraryPager(viewModelScope, LibrarySort.Added, ProfileGame::gameId) { sort, _, cursor, _ ->
            if (listId != null) {
                readList(listId, sort, cursor)
            } else {
                readTab(profiles.games(handle, status.value, sort, cursor))
            }
        }
    private val wishlist =
        LibraryPager(viewModelScope, LibrarySort.Added, ProfileGame::gameId) { sort, _, cursor, _ ->
            readTab(profiles.wishlist(handle, sort, cursor))
        }
    private val lists =
        LibraryPager(viewModelScope, LibrarySort.Added, ProfileList::id) { _, _, cursor, _ ->
            readTab(profiles.lists(handle, cursor))
        }

    val state: StateFlow<PublicProfileState> =
        combine(overview, mine, auth.state, ::Inputs)
            .combine(
                combine(tab, status, combine(games.state, wishlist.state, lists.state, ::Pages), openList, ::Parts),
                ::toState,
            ).stateIn(viewModelScope, SharingStarted.Eagerly, PublicProfileState.Loading)

    override fun onLoad() {
        viewModelScope.launch {
            auth.state
                .map { (it as? AuthState.SignedIn)?.userId }
                .distinctUntilChanged()
                .collect(::followAccount)
        }
        loadOverview()
        startShownPart()
    }

    override fun onRefresh() {
        loadOverview()
        shownPager()?.reload()
    }

    /**
     * Shows [section] of the same profile. Its first show reads it, and after that it shows at once with what it had
     * loaded. The owner may have changed their library or their profile in between, so for them the overview and the
     * tab are also read again behind what shows, unless they come [back], which leaves the page as they left it.
     */
    fun show(
        section: UserSection,
        back: Boolean = false,
    ) {
        if (listId != null) return
        val isOwn = (state.value as? PublicProfileState.Ready)?.isOwn == true
        val isFirst = section !in startedTabs
        tab.value = section
        if (isFirst) startShownPart()
        if (back) return
        if (isOwn) loadOverview()
        if (!isFirst) shownPager()?.run { if (isOwn) reload() else retry() }
    }

    /** Reads again what failed. */
    fun retry() {
        if (overview.value is OverviewRead.Failed) loadOverview()
        shownPager()?.retry()
    }

    fun setSort(sort: LibrarySort) {
        shownPager()?.setSort(sort)
    }

    /** Narrows the Games tab to one status, or to every status with null. */
    fun setStatus(status: LibraryStatus?) {
        if (listId != null || tab.value != UserSection.Games || this.status.value == status) return
        this.status.value = status
        games.reload()
    }

    fun loadMore() {
        shownPager()?.loadMore()
    }

    /** What pages on the part that shows: nothing on the overview, which comes whole. */
    private fun shownPager(): LibraryPager<*>? =
        when {
            listId != null || tab.value == UserSection.Games -> games
            tab.value == UserSection.Wishlist -> wishlist
            tab.value == UserSection.Lists -> lists
            else -> null
        }

    private fun startShownPart() {
        if (startedTabs.add(tab.value)) shownPager()?.start()
    }

    private fun loadOverview() {
        overviewJob?.cancel()
        overviewJob =
            viewModelScope.launch {
                val read =
                    when (val result = profiles.overview(handle)) {
                        is ProfileResult.Done -> OverviewRead.Done(result.value)
                        is ProfileResult.Failed -> result.problem.toOverviewRead()
                    }
                // The owner may have just turned it off, which their settings from before do not say.
                if (read == OverviewRead.NotAvailable && overview.value != OverviewRead.Loading) {
                    mineUser?.let { readMine(it) }
                }
                // A failure to read it again leaves the profile that shows. One that is not available any more goes.
                if (read !is OverviewRead.Failed || overview.value !is OverviewRead.Done) overview.value = read
            }
    }

    /** What a tab read. When it is not found, the whole profile may be gone, so the overview is read again. */
    private fun <T> readTab(result: ProfileResult<LibraryPage<T>>): LibraryRead<LibraryPage<T>> {
        val isNotFound = result is ProfileResult.Failed && result.problem == ProfileProblem.NotAvailable
        if (isNotFound && overview.value is OverviewRead.Done) loadOverview()
        return result.toRead()
    }

    /**
     * One page of the open list. The first page asks for [id], the address as it was opened, which may be the first 8
     * characters of the list's ID. Every later page asks for the whole ID that answer named, so a cursor, which belongs
     * to one list, never meets another list that the same 8 characters came to mean. A cursor the API refuses can never
     * work again, so the list is read again from its first page instead of asking with it once more. That happens once:
     * a grid that pages by itself would otherwise ask an API that refuses every cursor without end.
     */
    private suspend fun readList(
        id: String,
        sort: LibrarySort,
        cursor: String?,
    ): LibraryRead<LibraryPage<ProfileGame>> =
        when (val result = profiles.list(handle, if (cursor == null) id else openedId ?: id, sort, cursor)) {
            is ProfileResult.Done -> {
                result.value.list?.let {
                    openedId = it.id
                    openList.value = OpenList.Shown(it)
                }
                if (cursor != null) startedOver = false
                LibraryRead.Value(result.value.page)
            }
            is ProfileResult.Failed -> {
                if (result.problem == ProfileProblem.NotAvailable) openList.value = OpenList.NotAvailable
                val refused = cursor != null && result.problem == ProfileProblem.Invalid(INVALID_CURSOR)
                if (refused && !startedOver) {
                    startedOver = true
                    viewModelScope.launch { games.reload() }
                    LibraryRead.Dropped
                } else {
                    LibraryRead.Failed(result.problem.toFailure())
                }
            }
        }

    private fun followAccount(userId: String?) {
        mineJob?.cancel()
        mineUser = userId
        if (userId == null) {
            mine.value = MineRead.NotRead
            return
        }
        mine.value = MineRead.Reading
        mineJob = viewModelScope.launch { readMine(userId) }
    }

    /** Reads the settings of [userId], who is signed in. A failure keeps the ones that are known already. */
    private suspend fun readMine(userId: String) {
        val read = profiles.mine()
        // A read that finishes after another account signed in is for nobody.
        if (mineUser != userId) return
        if (read is ProfileResult.Done) {
            mine.value = MineRead.Done(read.value)
        } else if (mine.value !is MineRead.Done) {
            mine.value = MineRead.Failed
        }
    }

    private fun toState(
        inputs: Inputs,
        parts: Parts,
    ): PublicProfileState {
        val own = (inputs.mine as? MineRead.Done)?.profile
        return when (val read = inputs.overview) {
            OverviewRead.Loading -> PublicProfileState.Loading
            is OverviewRead.Failed -> PublicProfileState.Failed(read.failure)
            OverviewRead.NotAvailable -> notAvailable(inputs, own)
            is OverviewRead.Done ->
                PublicProfileState.Ready(
                    overview = read.overview,
                    isOwn = own?.handle.equals(read.overview.header.handle, ignoreCase = true),
                    tab = parts.tab,
                    status = parts.status,
                    games = parts.pages.games,
                    wishlist = parts.pages.wishlist,
                    lists = parts.pages.lists,
                    list = parts.list,
                )
        }
    }

    private fun notAvailable(
        inputs: Inputs,
        own: OwnProfile?,
    ): PublicProfileState {
        // Who is looking is not known yet, so the page waits instead of saying "not available" to its own owner.
        val waiting =
            inputs.account == AuthState.Unknown ||
                (inputs.account is AuthState.SignedIn && inputs.mine in setOf(MineRead.NotRead, MineRead.Reading))
        val isOwnAndOff = own != null && own.handle.equals(handle, ignoreCase = true) && !own.isPublic
        return when {
            waiting -> PublicProfileState.Loading
            isOwnAndOff -> PublicProfileState.OwnPrivate(checkNotNull(own))
            else -> PublicProfileState.NotAvailable
        }
    }

    private class Inputs(
        val overview: OverviewRead,
        val mine: MineRead,
        val account: AuthState,
    )

    private class Pages(
        val games: PagerState<ProfileGame>,
        val wishlist: PagerState<ProfileGame>,
        val lists: PagerState<ProfileList>,
    )

    private class Parts(
        val tab: UserSection,
        val status: LibraryStatus?,
        val pages: Pages,
        val list: OpenList,
    )
}

// The code of a 400 for a cursor the API cannot open, as the contract names it.
private const val INVALID_CURSOR = "invalid_cursor"

private fun <T> ProfileResult<LibraryPage<T>>.toRead(): LibraryRead<LibraryPage<T>> =
    when (this) {
        is ProfileResult.Done -> LibraryRead.Value(value)
        is ProfileResult.Failed -> LibraryRead.Failed(problem.toFailure())
    }

private fun ProfileProblem.toFailure(): LibraryReadFailure =
    when (this) {
        ProfileProblem.Network -> LibraryReadFailure.Network
        ProfileProblem.NotAvailable -> LibraryReadFailure.NotFound
        is ProfileProblem.RateLimited -> LibraryReadFailure.TooManyRequests
        is ProfileProblem.Unavailable -> LibraryReadFailure.Unavailable
        else -> LibraryReadFailure.Unreadable
    }

private fun ProfileProblem.toOverviewRead(): OverviewRead =
    when (this) {
        ProfileProblem.NotAvailable -> OverviewRead.NotAvailable
        else -> OverviewRead.Failed(toFailure())
    }

private sealed interface OverviewRead {
    object Loading : OverviewRead

    object NotAvailable : OverviewRead

    class Failed(
        val failure: LibraryReadFailure,
    ) : OverviewRead

    class Done(
        val overview: ProfileOverview,
    ) : OverviewRead
}

private sealed interface MineRead {
    object NotRead : MineRead

    object Reading : MineRead

    object Failed : MineRead

    class Done(
        val profile: OwnProfile,
    ) : MineRead
}
