// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.ui.common.ScreenViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * The library buttons of one game's page. [gameIds] is the game the page shows now, which changes when the page
 * switches to another version in place. The game's standing is read when a signed-in page opens and kept for a minute.
 * The wishlist button works for a game that is not in the collection.
 */
class GameLibraryViewModel(
    private val gameIds: StateFlow<Long>,
    private val repository: LibraryRepository,
) : ScreenViewModel() {
    /** The game whose standing could not be read, so a failure of a game left behind speaks for no other. */
    private val failedFor = MutableStateFlow<Long?>(null)
    private var reading: Job? = null
    private var loadedFor: Pair<String, Long>? = null

    val state: StateFlow<GameLibraryState> =
        combine(repository.account, repository.memory, failedFor, gameIds) { account, memory, failedGame, gameId ->
            when (account) {
                AuthState.Unknown -> GameLibraryState.Unknown
                AuthState.SignedOut -> GameLibraryState.SignedOut
                is AuthState.SignedIn ->
                    when (val standing = memory.games[gameId]?.standing) {
                        null -> if (failedGame == gameId) GameLibraryState.Failed else GameLibraryState.Unknown
                        GameStanding.NotInLibrary -> GameLibraryState.NotInLibrary
                        GameStanding.OnWishlist -> GameLibraryState.OnWishlist
                        is GameStanding.InCollection -> GameLibraryState.InCollection(standing.status)
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, GameLibraryState.Unknown)

    /**
     * The player's lists the game shown is on, in the order the library keeps them, for "On your lists" under the
     * buttons. Empty until the game's standing and the lists' names are both read, and for a game on no list.
     */
    val lists: StateFlow<List<GameOnList>> =
        combine(repository.memory, gameIds) { memory, gameId ->
            val ids = memory.games[gameId]?.listIds.orEmpty()
            if (ids.isEmpty()) {
                emptyList()
            } else {
                memory.summary
                    ?.lists
                    .orEmpty()
                    .filter { it.id in ids }
                    .map { GameOnList(it.id, it.name) }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    override fun onLoad() {
        viewModelScope.launch { combine(repository.account, gameIds, ::Pair).collect { follow(it.first, it.second) } }
    }

    override fun onRefresh() {
        read()
    }

    private fun follow(
        account: AuthState,
        gameId: Long,
    ) {
        if (account is AuthState.SignedIn && loadedFor != account.userId to gameId) {
            loadedFor = account.userId to gameId
            read()
        } else if (account !is AuthState.SignedIn) {
            loadedFor = null
            reading?.cancel()
            failedFor.value = null
        }
    }

    /** Reads the game shown now. A read that is still running for another game is cancelled: its answer is stale. */
    private fun read() {
        val gameId = gameIds.value
        failedFor.value = null
        reading?.cancel()
        reading =
            viewModelScope.launch {
                val readFailed = repository.readGame(gameId) is LibraryRead.Failed
                val record = repository.memory.value.games[gameId]
                val isOnAList = !record?.listIds.isNullOrEmpty()
                if (readFailed) {
                    failedFor.value = gameId
                } else if (isOnAList) {
                    // The game is on a list, and its name is in the lists' summary, which this page may not have read.
                    repository.refreshSummary(maxAge = LISTS_MAX_AGE)
                }
            }
    }

    /** Tries again after the standing could not be read. */
    fun retry() {
        if (state.value == GameLibraryState.Failed) read()
    }

    /**
     * Adds the game to the wishlist, or takes it off. A game in the collection has no wishlist button. [state] follows
     * the memory and the game shown a moment late, so a press acts only when the memory agrees with it for the game
     * shown now. A second press in the same tick, or one just after the page switched to another edition, then does
     * nothing instead of acting on what the page showed before.
     */
    fun toggleWishlist() {
        val gameId = gameIds.value
        val standing =
            repository.memory.value.games[gameId]
                ?.standing
        when {
            state.value == GameLibraryState.NotInLibrary && standing == GameStanding.NotInLibrary ->
                repository.setStatus(gameId, LibraryStatus.Wishlist)
            state.value == GameLibraryState.OnWishlist && standing == GameStanding.OnWishlist ->
                repository.removeFromWishlist(gameId)
        }
    }

    private companion object {
        /** How old the lists' names may be when a game page opens, as the picker allows. */
        val LISTS_MAX_AGE = 60.seconds
    }
}
