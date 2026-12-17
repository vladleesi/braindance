// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** A game on a shelf. [facts] is null when IGDB no longer knows the game: it can still be removed. */
data class ShelfEntry(
    val gameId: Long,
    val standing: GameStanding,
    val facts: LibraryGameFacts?,
)
