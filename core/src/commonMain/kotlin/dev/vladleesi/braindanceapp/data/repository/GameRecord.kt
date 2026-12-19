// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** What is known about one game: where it stands and which lists hold it. */
data class GameRecord(
    val standing: GameStanding,
    val listIds: Set<String>,
)
