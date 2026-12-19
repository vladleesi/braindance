// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

/** What taking a game off its shelf left: the optional fields it had, to restore on an undo, and the dates moved. */
internal class RemovedEntry(
    val fields: String?,
    val changed: ChangedDates,
)
