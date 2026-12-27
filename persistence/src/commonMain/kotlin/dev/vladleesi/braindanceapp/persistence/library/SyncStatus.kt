// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure

/** What the background sync of the library is doing, for a banner or a retry button. */
sealed interface SyncStatus {
    /** Nothing to do, or the last run succeeded. */
    data object Idle : SyncStatus

    data object Syncing : SyncStatus

    /** The last run could not reach the server. [pending] changes wait on this device. */
    data class Offline(
        val pending: Int,
    ) : SyncStatus

    /** The last run failed for [failure]. [pending] changes wait on this device. */
    data class Failed(
        val failure: LibraryFailure,
        val pending: Int,
    ) : SyncStatus
}
