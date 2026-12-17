// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** A game on a list, with where it stands in the library. */
data class ListEntry(
    val gameId: Long,
    val standing: GameStanding,
    val facts: LibraryGameFacts?,
)
