// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Whether a library screen can show the player's library. */
enum class LibraryAccount {
    /** The session is not known yet. */
    Unknown,

    /** The stored session could not be read, so nobody knows who is signed in. A retry reads it again. */
    Unreadable,

    /** Nobody is signed in. Nothing is requested. */
    SignedOut,
    SignedIn,
}

internal fun AuthState.toLibraryAccount(unreadable: Boolean = false): LibraryAccount =
    when (this) {
        AuthState.Unknown -> if (unreadable) LibraryAccount.Unreadable else LibraryAccount.Unknown
        AuthState.SignedOut -> LibraryAccount.SignedOut
        is AuthState.SignedIn -> LibraryAccount.SignedIn
    }

/** What the repository says about the account, with a session that cannot be read told apart from one not known yet. */
internal fun LibraryRepository.libraryAccount(): Flow<LibraryAccount> =
    combine(account, accountUnreadable) { state, unreadable -> state.toLibraryAccount(unreadable) }

internal fun LibraryRepository.currentLibraryAccount(): LibraryAccount =
    account.value.toLibraryAccount(accountUnreadable.value)

/** A game on a library page: where it stands now, which changes at once when the player changes it. */
data class LibraryItem(
    val gameId: Long,
    val standing: GameStanding,
    /** Null when IGDB no longer knows the game. */
    val facts: LibraryGameFacts?,
)

/** The result of making a list: its [id] when it is on its way, otherwise what is wrong. */
data class NewListResult(
    val id: String?,
    val problem: ListFormProblem?,
)

/**
 * Cleans [name] and [description] with the library's rules and, when they pass and the player may have another list,
 * makes the list. Nothing is sent for a bad value. The id the repository returns is only a promise: when it is not in
 * the overview right after the call, nothing was made (the session ended, or the store refused), so there is no list
 * to show or open. The problems come in this order: nothing to save to, the limit, the name, the description.
 */
internal fun makeList(
    repository: LibraryRepository,
    name: String,
    description: String,
): NewListResult {
    val summary = repository.memory.value.summary ?: return NewListResult(null, ListFormProblem.NotAvailable)
    if (summary.lists.size >= summary.caps.lists) return NewListResult(null, ListFormProblem.AtLimit)
    val cleanName = LibraryRules.cleanName(name) ?: return NewListResult(null, ListFormProblem.Name)
    val cleanDescription =
        LibraryRules.cleanDescription(description) ?: return NewListResult(null, ListFormProblem.Description)
    val id = repository.createList(cleanName, cleanDescription.ifEmpty { null })
    return if (repository.hasList(id)) NewListResult(id, null) else NewListResult(null, ListFormProblem.NotAvailable)
}

/** Whether the overview holds the list [listId] right now. */
internal fun LibraryRepository.hasList(listId: String): Boolean =
    memory.value.summary
        ?.lists
        ?.any { it.id == listId } == true
