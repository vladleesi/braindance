// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** What is known about one game: where it stands and which lists hold it. */
data class GameRecord(
    val standing: GameStanding,
    val listIds: Set<String>,
)
