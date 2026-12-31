// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.AchievementWord
import dev.vladleesi.braindanceapp.data.library.AchievementWords
import dev.vladleesi.braindanceapp.data.library.CopyPlace
import dev.vladleesi.braindanceapp.data.library.CopyRules
import dev.vladleesi.braindanceapp.data.library.EditionChoices
import dev.vladleesi.braindanceapp.data.library.EditionRow
import dev.vladleesi.braindanceapp.data.library.GameLogDraft
import dev.vladleesi.braindanceapp.data.library.LogProblem

/** The log editor of one game. */
sealed interface GameLogState {
    /** [savedCount] grows with each save, so that a page says "Saved" once for each. */
    data class Closed(
        val savedCount: Int = 0,
    ) : GameLogState

    data class Opening(
        val game: LogGame,
    ) : GameLogState

    /** The log could not be read. */
    data class Failed(
        val game: LogGame,
        val problem: LogProblem,
    ) : GameLogState

    data class Open(
        val game: LogGame,
        val draft: GameLogDraft,
        val problem: LogProblem? = null,
        val saving: Boolean = false,
        /** The player asked to close or to remove with changes made, and is asked whether to discard them. */
        val confirmingDiscard: Boolean = false,
        /** What is asked about is a removal: discarding also takes the game out of the collection. */
        val removesOnDiscard: Boolean = false,
    ) : GameLogState {
        /** The game left the collection elsewhere. The draft stays to be copied, and nothing about it changes. */
        val isGameGone: Boolean get() = problem == LogProblem.NotInCollection

        /** A save got no answer and the check after it got none either, so the server may hold what was sent. */
        val isSaveUnknown: Boolean get() = draft.unconfirmed != null && !isGameGone

        val edition: EditionRow?
            get() =
                EditionChoices.row(game.shownEdition, game.editions, draft.saved.editionId, draft.edited.editionId)

        /** The places to offer, none for a kind of copy without them. */
        val places: List<CopyPlace> get() = CopyRules.offeredPlaces(draft.edited.copy, game.platforms)

        val achievements: AchievementWord
            get() = AchievementWords.forPlatform(game.platforms.firstOrNull { it.id == draft.edited.platformId })
    }
}
