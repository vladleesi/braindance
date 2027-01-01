// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.datetime.LocalDate

object LogDates {
    /** The first day a log takes. */
    val earliest = LocalDate.parse("1970-01-01")

    /**
     * What is wrong with a start and finish date, or null. Each is the player's own calendar day as "2026-12-30", or
     * null. [today] is the day on the player's device, the last one a log takes.
     */
    fun problem(
        startedOn: String?,
        finishedOn: String?,
        today: LocalDate,
    ): LogProblem? {
        // Comparisons, not a range of days: a range costs too much to build for each of a file's thousands of rows.
        val start =
            startedOn?.let { day ->
                parseDay(day)?.takeIf { it >= earliest && it <= today } ?: return LogProblem.StartOutOfRange
            }
        val finish =
            finishedOn?.let { day ->
                parseDay(day)?.takeIf { it >= earliest && it <= today } ?: return LogProblem.FinishOutOfRange
            }
        return LogProblem.FinishBeforeStart.takeIf { start != null && finish != null && finish < start }
    }
}
