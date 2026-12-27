// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure

/** How a sync the player asked for ended. */
sealed interface SyncResult {
    data object Synced : SyncResult

    data class Failed(
        val failure: LibraryFailure,
    ) : SyncResult

    /** Nobody is signed in, or the session ended during the run. */
    data object SignedOut : SyncResult
}
