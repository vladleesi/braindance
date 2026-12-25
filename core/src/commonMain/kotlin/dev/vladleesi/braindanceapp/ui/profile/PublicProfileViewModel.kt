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
 * One page of someone's public profile: its overview, one of its tabs, or one of its lists. Every page reads the
 * overview, which gives the header and the tab counts, and the page's own part, both at once. Nothing is kept after the
 * page: another person's profile never reaches storage, and a page that opens again reads again.
 *
 * Other people's pages read with no sign-in. When the player is signed in it also reads their own settings, which says
 * whether this is their own profile (Edit profile, the Public tag) and lets a private one show its notice instead of
 * "not available". A failure of that read leaves the page as any visitor sees it.
 */
class PublicProfileViewModel(
    val handle: String,
    val tab: UserSection,
    val listId: String?,
    private val profiles: ProfileRepository,
    private val auth: AuthRepository,
) : ScreenViewModel() {
    private val overview = MutableStateFlow<OverviewRead>(OverviewRead.Loading)
    private val mine = MutableStateFlow<MineRead>(MineRead.NotRead)
    private val status = MutableStateFlow<LibraryStatus?>(null)
    private val openList = MutableStateFlow<OpenList>(if (listId == null) OpenList.None else OpenList.Loading)
    private var mineUser: String? = null
    private var mineJob: Job? = null

    private val games =
        LibraryPager(viewModelScope, LibrarySort.Added, ProfileGame::gameId) { sort, _, cursor ->
            when {
                listId != null -> readList(listId, sort, cursor)
                tab == UserSection.Games -> profiles.games(handle, status.value, sort, cursor).toRead()
                tab == UserSection.Wishlist -> profiles.wishlist(handle, sort, cursor).toRead()
                else -> LibraryRead.Dropped
            }
        }
    private val lists =
        LibraryPager(viewModelScope, LibrarySort.Added, ProfileList::id) { _, _, cursor ->
            profiles.lists(handle, cursor).toRead()
        }

    val state: StateFlow<PublicProfileState> =
        combine(overview, mine, auth.state, status, games.state) { overviewRead, mineRead, account, chip, gamePage ->
            Inputs(overviewRead, mineRead, account, chip, gamePage)
        }.combine(combine(lists.state, openList) { listPage, list -> listPage to list }) { inputs, (listPage, list) ->
            toState(inputs, listPage, list)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, PublicProfileState.Loading)

    override fun onLoad() {
        viewModelScope.launch {
            auth.state
                .map { (it as? AuthState.SignedIn)?.userId }
                .distinctUntilChanged()
                .collect(::followAccount)
        }
        loadOverview()
        startPart()
    }

    override fun onRefresh() {
        loadOverview()
        startPart(reload = true)
    }

    /** Reads again what failed. */
    fun retry() {
        if (overview.value is OverviewRead.Failed) loadOverview()
        when {
            showsGames -> games.retry()
            tab == UserSection.Lists -> lists.retry()
        }
    }

    fun setSort(sort: LibrarySort) = games.setSort(sort)

    /** Narrows the Games tab to one status, or to every status with null. */
    fun setStatus(status: LibraryStatus?) {
        if (tab != UserSection.Games || this.status.value == status) return
        this.status.value = status
        games.reload()
    }

    fun loadMore() {
        when {
            showsGames -> games.loadMore()
            tab == UserSection.Lists -> lists.loadMore()
        }
    }

    // The Games and Wishlist tabs and an open list all show games. The Lists tab, with no list open, shows lists.
    private val showsGames: Boolean get() = listId != null || tab == UserSection.Games || tab == UserSection.Wishlist

    private fun startPart(reload: Boolean = false) {
        when {
            showsGames -> if (reload) games.reload() else games.start()
            tab == UserSection.Lists -> if (reload) lists.reload() else lists.start()
        }
    }

    private fun loadOverview() {
        viewModelScope.launch {
            overview.value =
                when (val result = profiles.overview(handle)) {
                    is ProfileResult.Done -> OverviewRead.Done(result.value)
                    is ProfileResult.Failed -> result.problem.toOverviewRead()
                }
        }
    }

    private suspend fun readList(
        id: String,
        sort: LibrarySort,
        cursor: String?,
    ): LibraryRead<LibraryPage<ProfileGame>> =
        when (val result = profiles.list(handle, id, sort, cursor)) {
            is ProfileResult.Done -> {
                result.value.list?.let { openList.value = OpenList.Shown(it) }
                LibraryRead.Value(result.value.page)
            }
            is ProfileResult.Failed -> {
                if (result.problem == ProfileProblem.NotAvailable) openList.value = OpenList.NotAvailable
                LibraryRead.Failed(result.problem.toFailure())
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
        mineJob =
            viewModelScope.launch {
                val read = profiles.mine()
                // A read that finishes after another account signed in is for nobody.
                if (mineUser != userId) return@launch
                mine.value = if (read is ProfileResult.Done) MineRead.Done(read.value) else MineRead.Failed
            }
    }

    private fun toState(
        inputs: Inputs,
        listPage: PagerState<ProfileList>,
        list: OpenList,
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
                    status = inputs.status,
                    games = inputs.games,
                    lists = listPage,
                    list = list,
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
        val status: LibraryStatus?,
        val games: PagerState<ProfileGame>,
    )
}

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
    data object Loading : OverviewRead

    data object NotAvailable : OverviewRead

    data class Failed(
        val failure: LibraryReadFailure,
    ) : OverviewRead

    data class Done(
        val overview: ProfileOverview,
    ) : OverviewRead
}

private sealed interface MineRead {
    data object NotRead : MineRead

    data object Reading : MineRead

    data object Failed : MineRead

    data class Done(
        val profile: OwnProfile,
    ) : MineRead
}
