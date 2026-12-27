// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/**
 * Where a read of each date becomes current. The server dates a game again when it crosses between the wishlist and
 * the collection, comes back after a removal, or is put back on a list, so a date read before such a change is not the
 * server's any more. The repository counts its changes in a sequence and stamps every page row with the point its read
 * started at. A row shows its date only while its stamp is not older than the point from which reads of its key are
 * current: [entry] for a shelf row, [listItem] for a list row. A missing key counts from 0. A value only grows, so a
 * date that was hidden stays hidden until a newer read replaces the row.
 *
 * [sequence] is the phone's own counter (the web counts in the repository and leaves it 0). [floor] raises every key
 * at once, as a replaced database does.
 */
data class DatesCurrentFrom(
    val entries: Map<Long, Long> = emptyMap(),
    val listItems: Map<String, Map<Long, Long>> = emptyMap(),
    val sequence: Long = 0,
    val floor: Long = 0,
) {
    /** The point from which a read of the shelf date of [gameId] is current. */
    fun entry(gameId: Long): Long = maxOf(floor, entries[gameId] ?: 0L)

    /** The point from which a read of the date of [gameId] on [listId] is current. */
    fun listItem(
        listId: String,
        gameId: Long,
    ): Long = maxOf(floor, listItems[listId]?.get(gameId) ?: 0L)

    /**
     * Moves the sequence on by one and makes reads of these keys current only from the new point. Each map is copied
     * once, however many keys come, since a run or a deleted list can report thousands of them.
     */
    fun stamped(
        entryKeys: Set<Long>,
        itemKeys: Set<ListGameKey>,
    ): DatesCurrentFrom {
        val at = sequence + 1
        val shelf: Map<Long, Long> =
            if (entryKeys.isEmpty()) {
                entries
            } else {
                HashMap(entries).also { copy -> for (gameId in entryKeys) copy[gameId] = maxOf(copy[gameId] ?: 0L, at) }
            }
        val lists: Map<String, Map<Long, Long>> =
            if (itemKeys.isEmpty()) {
                listItems
            } else {
                HashMap(listItems).also { copy ->
                    val touched = HashMap<String, HashMap<Long, Long>>()
                    for (key in itemKeys) {
                        val own = touched.getOrPut(key.listId) { HashMap(copy[key.listId].orEmpty()) }
                        own[key.gameId] = maxOf(own[key.gameId] ?: 0L, at)
                    }
                    copy.putAll(touched)
                }
            }
        return copy(entries = shelf, listItems = lists, sequence = at)
    }

    /** The dates after the database was replaced: nothing read before is current, and no key is kept. */
    fun afterReplacedDatabase(): DatesCurrentFrom {
        val at = sequence + 1
        return DatesCurrentFrom(sequence = at, floor = at)
    }

    companion object {
        /** Reads of a key whose change is still on its way never become current. */
        const val ON_ITS_WAY = Long.MAX_VALUE

        val Empty = DatesCurrentFrom()
    }
}
