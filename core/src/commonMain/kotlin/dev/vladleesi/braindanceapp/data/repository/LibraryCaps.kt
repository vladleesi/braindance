// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** What one account may hold. The backend refuses what goes past these. */
data class LibraryCaps(
    val games: Int,
    val lists: Int,
    val gamesPerList: Int,
    val listGamesTotal: Int,
)
