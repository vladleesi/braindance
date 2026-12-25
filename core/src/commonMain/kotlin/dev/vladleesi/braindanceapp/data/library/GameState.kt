// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Whether a game is in the library, and on which lists. */
@Serializable
data class GameState(
    val entry: GameStateEntry? = null,
    @SerialName("list_ids") val listIds: List<String>,
)
