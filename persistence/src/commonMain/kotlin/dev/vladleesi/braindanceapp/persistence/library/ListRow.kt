// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(tableName = "lists", indices = [Index(value = ["present", "created_at", "id"])])
internal data class ListRow(
    @PrimaryKey val id: String,
    /** False while a delete of the list is waiting to be sent. */
    val present: Boolean,
    val name: String?,
    val description: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    /** Null when the server does not have the list yet. */
    @ColumnInfo(name = "server_name") val serverName: String?,
    @ColumnInfo(name = "server_description") val serverDescription: String?,
    @ColumnInfo(name = "server_version") val serverVersion: Long?,
    @ColumnInfo(name = "seen_generation") val seenGeneration: Long,
    /** Whether the list shows on the owner's public profile, with a waiting change applied. Added in schema 2. */
    @ColumnInfo(name = "is_public", defaultValue = "0") val isPublic: Boolean = false,
    /** What the server last said about [isPublic]. Added in schema 2. */
    @ColumnInfo(name = "server_is_public", defaultValue = "0") val serverIsPublic: Boolean = false,
)
