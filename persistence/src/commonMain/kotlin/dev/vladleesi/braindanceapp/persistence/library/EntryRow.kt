// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

internal const val SHELF_ABSENT = 0
internal const val SHELF_COLLECTION = 1
internal const val SHELF_WISHLIST = 2

@Entity(
    tableName = "entries",
    indices = [
        Index(value = ["shelf", "added_at", "game_id"]),
        Index(value = ["status", "added_at", "game_id"]),
    ],
)
internal data class EntryRow(
    @PrimaryKey @ColumnInfo(name = "game_id") val gameId: Long,
    /** [SHELF_ABSENT], [SHELF_COLLECTION], or [SHELF_WISHLIST]. */
    val shelf: Int,
    /** The API name of the status, unknown names kept. Null when [shelf] is [SHELF_ABSENT]. */
    val status: String?,
    /** JSON of the optional fields (rating, hours, platform_id, started_on, finished_on, notes) that are set. */
    val fields: String?,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    /** Null when the server has no entry. */
    @ColumnInfo(name = "server_status") val serverStatus: String?,
    @ColumnInfo(name = "server_fields") val serverFields: String?,
    @ColumnInfo(name = "server_added_at") val serverAddedAt: Long?,
    @ColumnInfo(name = "server_version") val serverVersion: Long?,
    @ColumnInfo(name = "seen_generation") val seenGeneration: Long,
)
