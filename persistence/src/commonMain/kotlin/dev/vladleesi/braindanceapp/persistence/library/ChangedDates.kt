// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.ListGameKey

/**
 * The date keys whose shown date a write changed: a game's shelf date, or a game's date on a list. A page that was read
 * before it holds a date the database no longer has for these keys.
 */
internal class ChangedDates(
    val entries: Set<Long>,
    val items: Set<ListGameKey>,
) {
    val isEmpty: Boolean get() = entries.isEmpty() && items.isEmpty()

    operator fun plus(other: ChangedDates): ChangedDates =
        if (other.isEmpty) this else ChangedDates(entries + other.entries, items + other.items)

    companion object {
        val None = ChangedDates(emptySet(), emptySet())
    }
}
