// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlin.time.Instant

/**
 * A game on a list, with where it stands in the library. [addedAt] is when the game was added to the list, never when
 * it entered the library. [readSequence] is as on [ShelfEntry].
 */
data class ListEntry(
    val gameId: Long,
    val standing: GameStanding,
    val facts: LibraryGameFacts?,
    val addedAt: Instant,
    val readSequence: Long,
)
