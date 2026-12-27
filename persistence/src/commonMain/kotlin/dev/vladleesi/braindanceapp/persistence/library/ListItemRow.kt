// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index

@Entity(
    tableName = "list_items",
    primaryKeys = ["list_id", "game_id"],
    indices = [
        Index(value = ["list_id", "present", "added_at", "game_id"]),
        Index(value = ["game_id"]),
    ],
)
internal data class ListItemRow(
    @ColumnInfo(name = "list_id") val listId: String,
    @ColumnInfo(name = "game_id") val gameId: Long,
    val present: Boolean,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "server_present") val serverPresent: Boolean,
    @ColumnInfo(name = "server_added_at") val serverAddedAt: Long?,
    @ColumnInfo(name = "seen_generation") val seenGeneration: Long,
    /**
     * Whether the server has ever delivered or answered with this game on this list, live or removed. Unlike
     * [serverPresent] it survives a removal, so a change sent later says `known`. Once set it is never cleared: a row
     * that is deleted starts again at false.
     */
    @ColumnInfo(name = "server_seen", defaultValue = "0") val serverSeen: Boolean = false,
)
