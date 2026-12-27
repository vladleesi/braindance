// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryGameFacts

/** Tells the library about a game the player is looking at, so a game added offline shows its name and cover. */
fun interface LibraryGameHints {
    /** [facts] come from the game's page. They fill in until the server's own facts arrive, and never replace them. */
    fun remember(
        gameId: Long,
        facts: LibraryGameFacts,
    )
}
