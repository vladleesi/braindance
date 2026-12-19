// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AddListGame(
    @SerialName("igdb_game_id") val igdbGameId: Long,
)
