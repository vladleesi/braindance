// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ListItem(
    @SerialName("list_id") val listId: String,
    @SerialName("igdb_game_id") val igdbGameId: Long,
    @SerialName("added_at") val addedAt: String,
    val removed: Boolean,
)
