// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ShelfItem(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    val status: String? = null,
    @SerialName("added_at") val addedAt: String,
    val version: Long,
    /** Null when IGDB no longer knows the game. */
    val game: LibraryGame? = null,
)
