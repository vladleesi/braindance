// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.games.KnownGames

/** Remembers what a library card shows of the game [id]. A game IGDB no longer knows has no [facts]. */
internal fun KnownGames.remember(
    id: Long,
    facts: LibraryGameFacts?,
) {
    if (facts != null) remember(id, facts.name, facts.coverUrl, facts.adult)
}
