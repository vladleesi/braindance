// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A list, or the tombstone of one deleted for good. A tombstone has [deleted] true, no [name] or [description], and no
 * games: drop the list and its games, and expect no removals of them.
 */
@Serializable
data class LibraryList(
    val id: String,
    /** Null only on a deleted list. */
    val name: String? = null,
    val description: String? = null,
    @SerialName("game_count") val gameCount: Int,
    val deleted: Boolean,
    val version: Long,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    /** Whether the list shows on the owner's public profile. False on a tombstone. */
    @EncodeDefault
    @SerialName("public") val isPublic: Boolean = false,
)
