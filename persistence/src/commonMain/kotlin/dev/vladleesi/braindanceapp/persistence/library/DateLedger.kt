// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.ListGameKey

/**
 * What one write transaction did to the dates pages show. A key is touched by comparing what a page would show for it
 * at its first touch with what it shows after the last write: the shelf date of a game is `(shelf, added_at)` while
 * the entry is on a shelf, and the date of a game on a list is `added_at` while the item is present. A key is reported
 * only when it showed a date at its first touch and shows another or none at the end. A key that showed nothing was on
 * no page since its last change, which was reported then. So a rewrite of the same date, a change of status inside a
 * shelf, and a write of what the server holds report nothing.
 *
 * The ledger lives for one transaction. A transaction that throws is rolled back and its ledger is dropped, so a write
 * that never happened reports nothing.
 */
internal class DateLedger {
    private val firstEntries = HashMap<Long, ShownEntry?>()
    private val lastEntries = HashMap<Long, ShownEntry?>()
    private val firstItems = HashMap<ListGameKey, Long?>()
    private val lastItems = HashMap<ListGameKey, Long?>()

    private data class ShownEntry(
        val shelf: Int,
        val addedAt: Long,
    )

    /** Notes that the entry of [gameId], held as [before] by the caller, was written as [after] (null: deleted). */
    fun entryWritten(
        gameId: Long,
        before: EntryRow?,
        after: EntryRow?,
    ) {
        if (gameId !in firstEntries) firstEntries[gameId] = before?.shown()
        lastEntries[gameId] = after?.shown()
    }

    /** Notes that the item of [key], held as [before] by the caller, was written as [after] (null: deleted). */
    fun itemWritten(
        key: ListGameKey,
        before: ListItemRow?,
        after: ListItemRow?,
    ) {
        if (key !in firstItems) firstItems[key] = before?.shown()
        lastItems[key] = after?.shown()
    }

    fun changed(): ChangedDates =
        ChangedDates(
            entries = firstEntries.filter { (gameId, first) -> first != null && first != lastEntries[gameId] }.keys,
            items = firstItems.filter { (key, first) -> first != null && first != lastItems[key] }.keys,
        )

    private fun EntryRow.shown(): ShownEntry? = if (shelf == SHELF_ABSENT) null else ShownEntry(shelf, addedAt)

    private fun ListItemRow.shown(): Long? = if (present) addedAt else null
}
