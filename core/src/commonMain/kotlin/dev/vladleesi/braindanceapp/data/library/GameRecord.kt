// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** What is known about one game: where it stands and which lists hold it. */
data class GameRecord(
    val standing: GameStanding,
    val listIds: Set<String>,
    /** What the game's page shows of its log, or null for a game with none of it, or one not read yet. */
    val log: LogSummary? = null,
)
