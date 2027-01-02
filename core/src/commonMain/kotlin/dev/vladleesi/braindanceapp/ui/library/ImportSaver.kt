// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.api.backendJson
import dev.vladleesi.braindanceapp.data.library.ImportAnswer
import dev.vladleesi.braindanceapp.data.library.ImportRequest
import dev.vladleesi.braindanceapp.data.library.ImportRow
import dev.vladleesi.braindanceapp.data.library.ImportRowResult
import dev.vladleesi.braindanceapp.data.library.LibraryException
import dev.vladleesi.braindanceapp.data.library.LibraryProblem
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How one batch of an import ended. */
internal sealed interface BatchEnd {
    class Answered(
        val answer: ImportAnswer,
    ) : BatchEnd

    /**
     * The batch was given up. [uncertain] says that an attempt may have saved it all the same, which only an answer
     * for these games can settle.
     */
    class Stopped(
        val reason: ImportStopReason,
        val uncertain: Boolean,
        val retryAfter: Duration? = null,
    ) : BatchEnd
}

/**
 * [rows] as the requests that save them: [most] at a time, and fewer when long notes would make a request heavier than
 * the server takes.
 */
internal fun importBatches(
    rows: List<ImportRow>,
    most: Int,
): List<List<ImportRow>> {
    val batches = mutableListOf<MutableList<ImportRow>>()
    var size = 0
    for (row in rows) {
        val rowSize = backendJson.encodeToString(ImportRow.serializer(), row).encodeToByteArray().size
        if (batches.isEmpty() || batches.last().size == most || size + rowSize > LARGEST_BATCH) {
            batches += mutableListOf<ImportRow>()
            size = 0
        }
        batches.last() += row
        size += rowSize
    }
    return batches
}

/** The server takes 256 KiB, and this leaves room for what stands around the rows. */
private const val LARGEST_BATCH = 200 * 1024

/** Sends one batch of an import until the server answers it or sending it again makes no sense. */
internal class ImportSaver(
    private val remote: LibraryRemote,
) {
    /**
     * [mayAttempt] is asked right before each attempt, with nothing suspending in between, and [wait] passes the pause
     * before the next one.
     */
    suspend fun send(
        request: ImportRequest,
        mayAttempt: () -> Boolean,
        wait: suspend (Duration) -> Unit,
    ): BatchEnd {
        var rateLimited = 0
        var failed = 0
        var uncertain = false
        var reason = ImportStopReason.Other
        while (mayAttempt()) {
            val problem =
                try {
                    val answer = remote.saveImport(request)
                    if (answer.fits(request)) return BatchEnd.Answered(answer)
                    // It says as little about the games as an answer that was lost.
                    LibraryProblem.Unknown(status = 200, code = null)
                } catch (error: LibraryException) {
                    error.problem
                }
            reason = if (problem == LibraryProblem.Network) ImportStopReason.Connection else ImportStopReason.Other
            val refused = refusal(problem)
            val pause =
                when {
                    refused != null ->
                        return BatchEnd.Stopped(
                            refused,
                            uncertain,
                            (problem as? LibraryProblem.RateLimited)?.retryAfter,
                        )
                    problem is LibraryProblem.RateLimited ->
                        (problem.retryAfter ?: RATE_PAUSE).coerceAtMost(LONGEST_PAUSE).takeIf {
                            ++rateLimited <= RATE_LIMITED_ATTEMPTS
                        }
                    else -> {
                        rateLimited = 0
                        // Only a busy library says that it wrote nothing. Any other failure may follow a write.
                        if ((problem as? LibraryProblem.Unavailable)?.code != LIBRARY_BUSY) uncertain = true
                        PAUSES.getOrNull(failed++)
                    }
                } ?: break
            wait(pause)
        }
        return BatchEnd.Stopped(reason, uncertain)
    }

    /** Whether this answers [request]: the same import, one result for each game asked, and nothing left out. */
    private fun ImportAnswer.fits(request: ImportRequest): Boolean =
        record.id == request.importId &&
            results.map { it.igdbGameId }.sorted() == request.games.map { it.igdbGameId }.sorted() &&
            results.all { it.result in OUTCOMES && it.status != ImportRowResult.STATUS_NOT_TOLD }

    /** Why the server refused the batch without saving any of it, so that sending it again cannot help. */
    private fun refusal(problem: LibraryProblem): ImportStopReason? =
        when (problem) {
            LibraryProblem.SessionEnded -> ImportStopReason.SignedOut
            is LibraryProblem.RateLimited ->
                ImportStopReason.DailyLimit.takeIf { problem.code == "import_daily_limit" }
            is LibraryProblem.Unavailable -> ImportStopReason.Off.takeIf { problem.code == "imports_off" }
            is LibraryProblem.Conflict ->
                if (problem.code in SPENT_IDS) ImportStopReason.NewImport else ImportStopReason.Other
            is LibraryProblem.Invalid, is LibraryProblem.NotFound -> ImportStopReason.Other
            else -> null
        }

    private companion object {
        val PAUSES = listOf(2.seconds, 5.seconds)
        val RATE_PAUSE = 10.seconds
        val LONGEST_PAUSE = 60.seconds
        const val RATE_LIMITED_ATTEMPTS = 5
        const val LIBRARY_BUSY = "library_busy"
        val OUTCOMES = setOf("added", "moved", "updated", "unchanged", "deferred", "rejected")

        /** The conflicts after which the games still to save need a new import. */
        val SPENT_IDS = setOf("import_closed", "import_full", "import_mismatch", "import_undone")
    }
}
