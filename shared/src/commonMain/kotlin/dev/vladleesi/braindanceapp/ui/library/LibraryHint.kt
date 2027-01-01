// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryGameFacts
import dev.vladleesi.braindanceapp.ui.game.GameDetailsState

/** What a game's page tells the library about the game it shows. */
internal data class LibraryHint(
    val gameId: Long,
    val facts: LibraryGameFacts,
)

/**
 * The facts of the game the page shows, for the library to remember, or null when the page has none to give yet. They
 * come from the loaded page, or from the name and cover a page starts with, never in the middle of switching versions,
 * and only when that release is the one [shownGameId] names, so no hint pairs one game's id with another's name or
 * cover. An adult game or one without a cover has no cover URL, and the release is never given: the page does not know
 * it as the library does.
 */
internal fun libraryHintFor(
    state: GameDetailsState,
    shownGameId: Long,
): LibraryHint? {
    val details =
        when (state) {
            is GameDetailsState.Success -> state.gameDetails.takeUnless { state.isSwitchingVersion }
            is GameDetailsState.Loading -> state.preview
            is GameDetailsState.Error -> state.preview
            GameDetailsState.NotFound -> null
        } ?: return null
    if (details.releaseId.toLong() != shownGameId) return null
    return LibraryHint(
        gameId = shownGameId,
        facts =
            LibraryGameFacts(
                name = details.name,
                coverUrl = details.coverImageUrl.takeIf { it.isNotBlank() && !details.isAdult },
                release = null,
                adult = details.isAdult,
            ),
    )
}
