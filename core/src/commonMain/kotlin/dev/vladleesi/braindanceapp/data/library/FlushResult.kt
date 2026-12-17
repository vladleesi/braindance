// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.repository.LibraryFailure

/** How a [LibraryOutbox.flush] ended. */
sealed interface FlushResult {
    /** Nothing is pending any more. */
    data object Saved : FlushResult

    /** [pending] changes are still on this device, and [failure] says why. */
    data class NotSaved(
        val pending: Int,
        val failure: LibraryFailure,
    ) : FlushResult

    /** The session ended while sending, or was already gone when the flush began. */
    data object SessionEnded : FlushResult

    /**
     * The device's copy could not be opened or read in time, so nobody knows whether anything is pending. It is never
     * reported as [Saved]: signing out now could drop changes nobody has counted.
     */
    data object Unchecked : FlushResult
}
