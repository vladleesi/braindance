// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** Why a read gave no value. */
sealed interface LibraryReadFailure {
    /** Nobody is signed in, or the session is not known yet. */
    data object SignedOut : LibraryReadFailure

    data object Network : LibraryReadFailure

    /** The list or game is unknown, deleted, or another account's. */
    data object NotFound : LibraryReadFailure

    data object TooManyRequests : LibraryReadFailure

    data object Unavailable : LibraryReadFailure

    /** The answer broke the contract, such as a list without a name, or could not be read. */
    data object Unreadable : LibraryReadFailure
}
