// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** What one account may hold. The backend refuses what goes past these. */
data class LibraryCaps(
    val games: Int,
    val lists: Int,
    val gamesPerList: Int,
    val listGamesTotal: Int,
)
