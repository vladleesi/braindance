// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What one account may hold. The server enforces it and answers 409 past it. */
@Serializable
data class LibraryLimits(
    val games: Int,
    val lists: Int,
    @SerialName("games_per_list") val gamesPerList: Int,
    @SerialName("list_games_total") val listGamesTotal: Int,
)
