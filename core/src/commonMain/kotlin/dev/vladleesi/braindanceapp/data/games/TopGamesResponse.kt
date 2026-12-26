// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.games

import kotlinx.serialization.Serializable

/** The answer of `/v1/games/top-of-year`: the best rated games and the [year] they were released in. */
@Serializable
data class TopGamesResponse(
    val year: Int,
    val games: List<GameItem>,
)
