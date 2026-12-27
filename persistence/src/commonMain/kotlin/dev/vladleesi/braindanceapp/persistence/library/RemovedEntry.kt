// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/** What taking a game off its shelf left: the optional fields it had, to restore on an undo, and the dates moved. */
internal class RemovedEntry(
    val fields: String?,
    val changed: ChangedDates,
)
