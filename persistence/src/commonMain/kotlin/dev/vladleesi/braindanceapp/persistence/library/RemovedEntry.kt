// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.persistence.parseObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** What taking a game off its shelf left behind, for an undo of it. */
internal class RemovedEntry(
    /** The entry as it was, or null when there was none. */
    val row: EntryRow?,
    /** The change that waited for the entry, which the removal replaced. */
    val waiting: PendingRow?,
    /** The removal was dropped at once: the server never had the game, so there is nothing to tell it. */
    val isDropped: Boolean,
    /** The dates moved. */
    val changed: ChangedDates,
) {
    /**
     * The removed fields to send again when the server may have the removal, with the null of each field the player had
     * cleared and the server may not know of. Null when there are none.
     */
    fun fieldsToSendAgain(): String? {
        val cleared = parseObject(waiting?.fields).filterValues { it is JsonNull }
        val fields = JsonObject(parseObject(row?.fields) + cleared)
        return fields.takeIf { it.isNotEmpty() }?.toString()
    }
}
