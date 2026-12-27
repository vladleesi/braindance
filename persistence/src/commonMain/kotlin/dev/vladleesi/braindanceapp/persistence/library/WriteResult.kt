// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure

/** The answer to a local change: stored, or refused before anything was queued. */
internal sealed interface WriteResult {
    /** [changed] holds the date keys the change moved, which pages read before it no longer show right. */
    data class Done(
        val changed: ChangedDates,
    ) : WriteResult

    data class Refused(
        val failure: LibraryFailure,
    ) : WriteResult
}
