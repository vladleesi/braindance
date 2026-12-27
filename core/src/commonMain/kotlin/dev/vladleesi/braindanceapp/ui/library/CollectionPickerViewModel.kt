// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryMemory
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * The collection and lists picker of one game at a time: choose a status, tick lists, make a list, or remove the game.
 * Every choice is a command to the repository, which saves it in the background even after the picker is closed.
 */
class CollectionPickerViewModel(
    private val repository: LibraryRepository,
) : ViewModel() {
    /** The game the picker is open for, and where the screen that opened it showed the game. */
    private data class Request(
        val gameId: Long,
        val expected: GameStanding?,
    )

    private val request = MutableStateFlow<Request?>(null)
    private val readFailed = MutableStateFlow(false)
    private var reading: Job? = null

    /** The account that opened the picker, so a picker never outlives it: it is read when the account is known. */
    private var owner: String? = null

    private val mutableState = MutableStateFlow<PickerState>(PickerState.Closed)

    /**
     * What the picker shows. [open] sets it before it returns, so the first frame of an opened picker is already the
     * one that stays, and the repository's changes follow it from then on.
     */
    val state: StateFlow<PickerState> = mutableState.asStateFlow()

    init {
        // Each change is drawn from the values as they are now, not as the change carried them, so a change that was
        // on its way when the picker opened never brings back what it showed before.
        viewModelScope.launch {
            combine(request, repository.account, repository.memory, readFailed) { _, _, _, _ -> }
                .collect { mutableState.value = currentState() }
        }
        // The picker is about one account's game. When that account ends or another signs in, it closes for good, so
        // it never opens again for the next account.
        viewModelScope.launch { repository.account.collect(::follow) }
    }

    private fun currentState(): PickerState =
        pickerState(request.value, repository.account.value, repository.memory.value, readFailed.value)

    private fun follow(account: AuthState) {
        if (request.value == null) return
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

    /**
     * Opens the picker for [gameId], ready at once when the screen knows where the game stands ([expected]): its status
     * can be chosen and the game removed while its lists are still being read. It reads where the game stands and the
     * lists, unless they were read a minute ago.
     */
    fun open(
        gameId: Long,
        expected: GameStanding? = null,
    ) {
        owner = (repository.account.value as? AuthState.SignedIn)?.userId
        readFailed.value = false
        request.value = Request(gameId, expected)
        mutableState.value = currentState()
        read(gameId)
    }

    /**
     * Starts reading what the picker for [gameId] will show, for a player who is about to open it, such as one pointing
     * at its button. The repository answers a second read of the same game from the first, so this costs nothing more
     * when the picker then opens.
     */
    fun prefetch(gameId: Long) {
        if (repository.account.value !is AuthState.SignedIn) return
        viewModelScope.launch {
            repository.readGame(gameId)
            repository.refreshSummary(maxAge = FRESH)
        }
    }

    fun close() {
        reading?.cancel()
        request.value = null
        owner = null
        readFailed.value = false
        mutableState.value = PickerState.Closed
    }

    /** Reads again after a failure. */
    fun retry() {
        request.value?.gameId?.let(::read)
    }

    private fun read(gameId: Long) {
        reading?.cancel()
        readFailed.value = false
        reading =
            viewModelScope.launch {
                val standing = repository.readGame(gameId)
                val lists = repository.refreshSummary(maxAge = FRESH)
                if (request.value?.gameId == gameId &&
                    (standing is LibraryRead.Failed || lists is LibraryRead.Failed)
                ) {
                    readFailed.value = true
                }
            }
    }

    /** Puts the game in the collection with [status], or moves it there from the wishlist. */
    fun pickStatus(status: LibraryStatus) {
        val gameId = request.value?.gameId ?: return
        if (status != LibraryStatus.Wishlist) repository.setStatus(gameId, status)
    }

    fun removeFromCollection() {
        request.value?.gameId?.let(repository::removeFromCollection)
    }

    fun removeFromWishlist() {
        request.value?.gameId?.let(repository::removeFromWishlist)
    }

    /** Ticks or unticks the list [listId]. Nothing happens until the picker knows which lists the game is on. */
    fun toggleList(listId: String) {
        val gameId = request.value?.gameId ?: return
        val open = state.value as? PickerState.Open ?: return
        if (!open.listsKnown) return
        val ticked = open.lists.firstOrNull { it.list.id == listId }?.ticked ?: return
        repository.setOnList(listId, gameId, onList = !ticked)
    }

    /**
     * Takes the game off the list [listId], which the screen that opened the picker showed it on. It does not wait for
     * the picker to read the game's lists: a game that is no longer on the list stays off it.
     */
    fun removeFromList(listId: String) {
        val gameId = request.value?.gameId ?: return
        repository.setOnList(listId, gameId, onList = false)
    }

    /**
     * Makes a list named [name] and puts the game on it. Returns what is wrong, or null when the list is on its way.
     * The overview is read as it is now, not as the picker last showed it, so a list made a moment ago counts toward
     * the limit. The problems come in this order: nothing to save to, the limit, the name. The game is put on the new
     * list only once the overview holds it, because a change to a list that does not exist is dropped silently.
     */
    fun createList(name: String): ListFormProblem? {
        val gameId = request.value?.gameId ?: return ListFormProblem.NotAvailable
        val summary = repository.memory.value.summary ?: return ListFormProblem.NotAvailable
        if (summary.lists.size >= summary.caps.lists) return ListFormProblem.AtLimit
        val clean = LibraryRules.cleanName(name) ?: return ListFormProblem.Name
        val listId = repository.createList(clean, description = null)
        if (!repository.hasList(listId)) return ListFormProblem.NotAvailable
        repository.setOnList(listId, gameId, onList = true)
        return null
    }

    /**
     * The picker for [request], from what the repository holds. The game's standing comes from its record, or else from
     * where the opener showed it, and only with neither does the picker wait. The lists wait for the overview and for
     * the game's record, which says which of them it is on. A record is only made by a read of the game, which the
     * repository makes before it saves anything for it, so a record always knows the game's lists.
     */
    private fun pickerState(
        request: Request?,
        account: AuthState,
        memory: LibraryMemory,
        failed: Boolean,
    ): PickerState {
        if (request == null || account !is AuthState.SignedIn) return PickerState.Closed
        val record = memory.games[request.gameId]
        val summary = memory.summary
        val standing = record?.standing ?: request.expected
        return when {
            standing == null && failed -> PickerState.Failed(request.gameId)
            standing == null -> PickerState.Loading(request.gameId)
            else ->
                PickerState.Open(
                    gameId = request.gameId,
                    standing = standing,
                    lists =
                        summary?.lists?.map { list ->
                            PickerList(list, ticked = record != null && list.id in record.listIds)
                        } ?: emptyList(),
                    listsKnown = record != null && summary != null,
                    listsFailed = failed && (record == null || summary == null),
                    canCreateList = summary != null && summary.lists.size < summary.caps.lists,
                    caps = summary?.caps,
                )
        }
    }

    private companion object {
        /** The overview is read again when the picker opens with one older than this. */
        val FRESH = 60.seconds
    }
}
