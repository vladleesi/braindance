// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What a game's library buttons show. */
sealed interface GameLibraryState {
    /** The session or the game's standing is being read: placeholders. */
    data object Unknown : GameLibraryState

    /** Nobody is signed in: both buttons lead to sign-in. */
    data object SignedOut : GameLibraryState

    /** The standing could not be read, so the buttons offer to try again. */
    data object Failed : GameLibraryState

    data object NotInLibrary : GameLibraryState

    data object OnWishlist : GameLibraryState

    /** In the collection with [status], or without a label for a status this app does not know. */
    data class InCollection(
        val status: LibraryStatus?,
    ) : GameLibraryState
}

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
                if (repository.readGame(gameId) is LibraryRead.Failed) failedFor.value = gameId
            }
    }

    /** Tries again after the standing could not be read. */
    fun retry() {
        if (state.value == GameLibraryState.Failed) read()
    }

    /** Adds the game to the wishlist, or takes it off. A game in the collection has no wishlist button. */
    fun toggleWishlist() {
        val gameId = gameIds.value
        when (state.value) {
            GameLibraryState.NotInLibrary -> repository.setStatus(gameId, LibraryStatus.Wishlist)
            GameLibraryState.OnWishlist -> repository.removeFromWishlist(gameId)
            else -> Unit
        }
    }
}
