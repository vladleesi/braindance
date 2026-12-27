// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlin.time.Instant

/**
 * A game on a shelf. [facts] is null when IGDB no longer knows the game: it can still be removed. [addedAt] is when
 * the game came to this shelf's side of the library. It starts again when the game crosses between the wishlist and
 * the collection, or comes back after a removal. [readSequence] is the point in the repository's count of changes at
 * which the read that gave this entry started: the date is still the server's while no change that dates the game
 * again came after it ([DatesCurrentFrom]).
 */
data class ShelfEntry(
    val gameId: Long,
    val standing: GameStanding,
    val facts: LibraryGameFacts?,
    val addedAt: Instant,
    val readSequence: Long,
)
