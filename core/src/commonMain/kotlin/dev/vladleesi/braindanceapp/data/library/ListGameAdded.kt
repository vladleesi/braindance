// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The answer to adding a game to a list: the item, and the list's game count now. */
@Serializable
data class ListGameAdded(
    @SerialName("list_id") val listId: String,
    @SerialName("igdb_game_id") val igdbGameId: Long,
    @SerialName("added_at") val addedAt: String,
    val removed: Boolean,
    @SerialName("game_count") val gameCount: Int,
)
