// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The answer to saving a game's log. */
sealed interface LogSave {
    data object Saved : LogSave

    data class Failed(
        val problem: LogProblem,
    ) : LogSave

    /** The account changed or the session ended: there is nothing to show to anyone. */
    data object Dropped : LogSave
}
