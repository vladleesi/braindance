// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryCaps
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.data.repository.ListSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A list in the picker: ticked when the game is on it. */
data class PickerList(
    val list: ListSummary,
    val ticked: Boolean,
)

/** What the picker shows for the game it is open for. */
sealed interface PickerState {
    data object Closed : PickerState

    /** The game's standing or the lists are being read. */
    data class Loading(
        val gameId: Long,
    ) : PickerState

    /** Reading failed: the picker offers to try again. */
    data class Failed(
        val gameId: Long,
    ) : PickerState

    /**
     * [standing] decides what the status radios show. [lists] are the player's lists in creation order, and
     * [canCreateList] is false once the account's list limit is reached, with [caps] naming it.
     */
    data class Open(
        val gameId: Long,
        val standing: GameStanding,
        val lists: List<PickerList>,
        val canCreateList: Boolean,
        val caps: LibraryCaps,
    ) : PickerState
}

/**
 * The collection and lists picker of one game at a time: choose a status, tick lists, make a list, or remove the game.
 * Every choice is a command to the repository, which saves it in the background even after the picker is closed.
 */
class CollectionPickerViewModel(
    private val repository: LibraryRepository,
) : ViewModel() {
    private val target = MutableStateFlow<Long?>(null)
    private val readFailed = MutableStateFlow(false)
    private var reading: Job? = null

    /** The account that opened the picker, so a picker never outlives it: it is read when the account is known. */
    private var owner: String? = null

    val state: StateFlow<PickerState> =
        combine(target, repository.account, repository.memory, readFailed) { gameId, account, memory, failed ->
            val summary = memory.summary
            val record = gameId?.let { memory.games[it] }
            when {
                gameId == null || account !is AuthState.SignedIn -> PickerState.Closed
                record == null || summary == null ->
                    if (failed) {
                        PickerState.Failed(
                            gameId,
                        )
                    } else {
                        PickerState.Loading(gameId)
                    }
                else ->
                    PickerState.Open(
                        gameId = gameId,
                        standing = record.standing,
                        lists = summary.lists.map { PickerList(it, ticked = it.id in record.listIds) },
                        canCreateList = summary.lists.size < summary.caps.lists,
                        caps = summary.caps,
                    )
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, PickerState.Closed)

    init {
        // The picker is about one account's game. When that account ends or another signs in, it closes for good, so
        // it never opens again for the next account.
        viewModelScope.launch { repository.account.collect(::follow) }
    }

    private fun follow(account: AuthState) {
        if (target.value == null) return
        when (account) {
            AuthState.Unknown -> Unit
            AuthState.SignedOut -> close()
            is AuthState.SignedIn ->
                if (owner == null) {
                    owner = account.userId
                } else if (owner != account.userId) {
                    close()
                }
        }
    }

    /** Opens the picker for [gameId]: reads where it stands and the lists, unless they were read a minute ago. */
    fun open(gameId: Long) {
        owner = (repository.account.value as? AuthState.SignedIn)?.userId
        target.value = gameId
        read(gameId)
    }

    fun close() {
        reading?.cancel()
        target.value = null
        owner = null
        readFailed.value = false
    }

    /** Reads again after a failure. */
    fun retry() {
        target.value?.let(::read)
    }

    private fun read(gameId: Long) {
        reading?.cancel()
        readFailed.value = false
        reading =
            viewModelScope.launch {
                val standing = repository.readGame(gameId)
                val lists = repository.refreshSummary(maxAgeSeconds = FRESH_SECONDS)
                if (target.value == gameId && (standing is LibraryRead.Failed || lists is LibraryRead.Failed)) {
                    readFailed.value = true
                }
            }
    }

    /** Puts the game in the collection with [status], or moves it there from the wishlist. */
    fun pickStatus(status: LibraryStatus) {
        val gameId = target.value ?: return
        if (status != LibraryStatus.Wishlist) repository.setStatus(gameId, status)
    }

    fun removeFromCollection() {
        target.value?.let(repository::removeFromCollection)
    }

    fun removeFromWishlist() {
        target.value?.let(repository::removeFromWishlist)
    }

    fun toggleList(listId: String) {
        val gameId = target.value ?: return
        val open = state.value as? PickerState.Open ?: return
        val ticked = open.lists.firstOrNull { it.list.id == listId }?.ticked ?: return
        repository.setOnList(listId, gameId, onList = !ticked)
    }

    /**
     * Makes a list named [name] and puts the game on it. Returns what is wrong, or null when the list is on its way.
     * The overview is read as it is now, not as the picker last showed it, so a list made a moment ago counts toward
     * the limit. The problems come in this order: nothing to save to, the limit, the name. The game is put on the new
     * list only once the overview holds it, because a change to a list that does not exist is dropped silently.
     */
    fun createList(name: String): ListFormProblem? {
        val gameId = target.value ?: return ListFormProblem.NotAvailable
        val summary = repository.memory.value.summary ?: return ListFormProblem.NotAvailable
        if (summary.lists.size >= summary.caps.lists) return ListFormProblem.AtLimit
        val clean = LibraryRules.cleanName(name) ?: return ListFormProblem.Name
        val listId = repository.createList(clean, description = null)
        if (!repository.hasList(listId)) return ListFormProblem.NotAvailable
        repository.setOnList(listId, gameId, onList = true)
        return null
    }

    private companion object {
        /** The overview is read again when the picker opens with one older than this. */
        const val FRESH_SECONDS = 60
    }
}
