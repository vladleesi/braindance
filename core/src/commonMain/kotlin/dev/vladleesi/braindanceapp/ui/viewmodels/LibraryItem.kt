// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts

/** A game on a library page: where it stands now, which changes at once when the player changes it. */
data class LibraryItem(
    val gameId: Long,
    val standing: GameStanding,
    /** Null when IGDB no longer knows the game. */
    val facts: LibraryGameFacts?,
)
