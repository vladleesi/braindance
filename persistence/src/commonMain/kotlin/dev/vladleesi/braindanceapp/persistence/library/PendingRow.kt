// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index

/** One unsent change, the newest intent for its entity. */
@Entity(
    tableName = "pending_changes",
    primaryKeys = ["kind", "entity_key"],
    indices = [Index(value = ["next_attempt_at", "seq"])],
)
internal data class PendingRow(
    /** [KIND_ENTRY], [KIND_LIST], or [KIND_LIST_ITEM]. */
    val kind: String,
    /** The game ID, the list ID, or `listId/gameId`. */
    @ColumnInfo(name = "entity_key") val entityKey: String,
    @ColumnInfo(name = "list_id") val listId: String?,
    @ColumnInfo(name = "game_id") val gameId: Long?,
    /** JSON object of the fields to set. */
    val fields: String,
    val removed: Boolean,
    @ColumnInfo(name = "modified_at") val modifiedAt: Long,
    /** Grows with every local change merged into the row. */
    val revision: Long,
    /**
     * The newest revision sent whose answer has not been applied: in flight, or applied by a server whose answer was
     * lost. Only an answer for this change clears it. A change with a mark is never dropped as a no-op, because the
     * server may hold the revision the shadow does not yet show.
     */
    @ColumnInfo(name = "sent_revision") val sentRevision: Long?,
    val attempts: Int,
    @ColumnInfo(name = "next_attempt_at") val nextAttemptAt: Long,
    /** The order of first creation, so a list is made before games are put on it. */
    val seq: Long,
    /**
     * A JSON object of the time of each field of an entry that was changed before [modifiedAt], which is the time of
     * the others. Null when every field has [modifiedAt].
     */
    @ColumnInfo(name = "field_times") val fieldTimes: String? = null,
)

internal const val KIND_ENTRY = "entry"
internal const val KIND_LIST = "list"
internal const val KIND_LIST_ITEM = "list_item"
