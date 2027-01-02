// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.ImportLimits
import dev.vladleesi.braindanceapp.data.library.ImportMatch
import dev.vladleesi.braindanceapp.data.library.ImportMatchRow
import dev.vladleesi.braindanceapp.data.library.LibraryException
import dev.vladleesi.braindanceapp.data.library.LibraryProblem
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** Why the server's games for a list could not all be asked for. */
internal class MatchStop(
    val reason: ImportStopReason,
    val retryAfter: Duration? = null,
)

/**
 * Asks the server for the games of the rows, one request after another, until all have an answer or asking again makes
 * no sense. A request counts against the account and costs IGDB requests that all players share, so none is repeated
 * without a pause, and nothing that has an answer is asked again.
 */
internal class ImportMatcher(
    private val remote: LibraryRemote,
    private val time: TimeSource,
) {
    /**
     * Gives null once every row has an answer, or when [mayAttempt] says no. That is asked right before each request.
     * [wait] passes the pause before the next attempt, and is told when the pause is for a turn behind other players.
     * [answered] follows every answer.
     */
    suspend fun run(
        rows: ImportedRows,
        limits: ImportLimits,
        mayAttempt: () -> Boolean,
        wait: suspend (pause: Duration, isForTurn: Boolean) -> Unit,
        answered: () -> Unit,
    ): MatchStop? {
        while (mayAttempt()) {
            val left = rows.toAsk()
            val next = left.firstOrNull() ?: break
            // Rows with a game number come first, and go without the others.
            val batch =
                if (next.igdbGameId != null) {
                    left.takeWhile { it.igdbGameId != null }.take(limits.matchIdsPerRequest ?: 0)
                } else {
                    left.take(limits.matchTitlesPerRequest ?: 0)
                }
            when (val end = ask(batch, mayAttempt, wait)) {
                is MatchEnd.Answered -> {
                    if (!mayAttempt()) break
                    rows.answered(batch, end.matches)
                    answered()
                }
                is MatchEnd.Stopped -> return end.stop
                null -> break
            }
        }
        return null
    }

    /** One batch, or null when [mayAttempt] says no. */
    private suspend fun ask(
        rows: List<ImportMatchRow>,
        mayAttempt: () -> Boolean,
        wait: suspend (pause: Duration, isForTurn: Boolean) -> Unit,
    ): MatchEnd? {
        var failed = 0
        var unanswered = 0
        var rateLimited = 0
        var waitingSince: TimeMark? = null
        while (mayAttempt()) {
            val problem =
                try {
                    val matches = remote.matchImport(rows).results
                    val answersAll = matches.size == rows.size
                    if (answersAll && matches.any { it.result != ImportMatch.UNAVAILABLE }) {
                        return MatchEnd.Answered(matches)
                    }
                    if (answersAll && ++unanswered == UNANSWERED_CALLS) return stop(ImportStopReason.Other)
                    LibraryProblem.Unknown(status = 200, code = null)
                } catch (error: LibraryException) {
                    error.problem
                }
            val isWaitingForTurn = (problem as? LibraryProblem.Unavailable)?.code == BUSY
            val pause =
                when {
                    isWaitingForTurn -> {
                        val pause = (problem.retryAfter ?: TURN_PAUSE).coerceAtLeast(SHORTEST_TURN_PAUSE)
                        val since = waitingSince ?: time.markNow().also { waitingSince = it }
                        pause.takeIf { since.elapsedNow() + it <= LONGEST_TURN_WAIT }
                    }
                    problem is LibraryProblem.RateLimited -> {
                        val pause = problem.retryAfter ?: RATE_PAUSE
                        if (pause > LONGEST_PAUSE) return stop(ImportStopReason.DailyLimit, pause)
                        pause.takeIf { ++rateLimited <= RATE_LIMITED_ATTEMPTS }
                    }
                    else -> refusal(problem)?.let { return stop(it) } ?: PAUSES.getOrNull(failed++)
                }
            if (pause == null) {
                val reason =
                    if (problem == LibraryProblem.Network) ImportStopReason.Connection else ImportStopReason.Other
                return stop(reason)
            }
            wait(pause, isWaitingForTurn)
        }
        return null
    }

    private fun stop(
        reason: ImportStopReason,
        retryAfter: Duration? = null,
    ) = MatchEnd.Stopped(MatchStop(reason, retryAfter))

    /** Why asking again cannot help. */
    private fun refusal(problem: LibraryProblem): ImportStopReason? =
        when (problem) {
            LibraryProblem.SessionEnded -> ImportStopReason.SignedOut
            is LibraryProblem.NotFound -> ImportStopReason.Off
            is LibraryProblem.Unavailable -> ImportStopReason.Off.takeIf { problem.code == "imports_off" }
            is LibraryProblem.Invalid, is LibraryProblem.Conflict -> ImportStopReason.Other
            else -> null
        }

    private sealed interface MatchEnd {
        class Answered(
            val matches: List<ImportMatch>,
        ) : MatchEnd

        class Stopped(
            val stop: MatchStop,
        ) : MatchEnd
    }

    private companion object {
        const val BUSY = "import_busy"
        const val UNANSWERED_CALLS = 2
        const val RATE_LIMITED_ATTEMPTS = 5
        val PAUSES = listOf(2.seconds, 5.seconds)
        val TURN_PAUSE = 3.seconds
        val SHORTEST_TURN_PAUSE = 1.seconds
        val LONGEST_TURN_WAIT = 5.minutes
        val RATE_PAUSE = 10.seconds
        val LONGEST_PAUSE = 60.seconds
    }
}
