// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The answer to reading a game's log. */
sealed interface LogRead {
    data class Found(
        val log: GameLog,
    ) : LogRead

    /** The game is not in the library anymore. */
    data object Gone : LogRead

    data class Failed(
        val problem: LogProblem,
    ) : LogRead

    /** The account changed or the session ended: there is nothing to show to anyone. */
    data object Dropped : LogRead
}
