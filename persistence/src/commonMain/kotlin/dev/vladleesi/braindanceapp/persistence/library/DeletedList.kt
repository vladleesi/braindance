// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/** What hiding a list for its delete left: its name, and the dates of every game that was on it. */
internal class DeletedList(
    val name: String?,
    val changed: ChangedDates,
)
