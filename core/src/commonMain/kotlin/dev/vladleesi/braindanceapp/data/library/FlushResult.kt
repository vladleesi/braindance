// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** How a [LibraryOutbox.flush] ended. */
sealed interface FlushResult {
    /** Nothing is pending any more. */
    data object Saved : FlushResult

    /**
     * [pending] changes are still on this device, and [failure] says why. [LibraryFailure.ChangeNotSaved] says
     * instead that another change was refused and dropped, which the player has to hear before signing out.
     */
    data class NotSaved(
        val pending: Int,
        val failure: LibraryFailure,
    ) : FlushResult

    /** Nothing is pending, but a change was refused and dropped, and a sign-out has to say so. */
    data object Refused : FlushResult

    /** The session ended while sending, or was already gone when the flush began. */
    data object SessionEnded : FlushResult

    /**
     * The device's copy could not be opened or read in time, so nobody knows whether anything is pending. It is never
     * reported as [Saved]: signing out now could drop changes nobody has counted.
     */
    data object Unchecked : FlushResult
}
