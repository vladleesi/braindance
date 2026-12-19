// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

/** What applying one page of the feed changed. */
internal class PageEffects(
    val listGone: Boolean,
    val touchedGames: Set<Long>,
    val changed: Boolean,
    /** The date keys whose shown date the page changed, or the sweep that ended the resync deleted. */
    val changedDates: ChangedDates,
)
