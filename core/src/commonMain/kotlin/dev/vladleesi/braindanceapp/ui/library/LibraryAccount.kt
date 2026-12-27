// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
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
