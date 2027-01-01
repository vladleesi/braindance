// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The web's log of a game: the server's entry, read when the log opens and saved field by field. */
class RemoteGameLogs(
    private val repository: RemoteLibraryRepository,
) : GameLogs {
    override suspend fun read(gameId: Long): LogRead =
        when (val result = repository.readEntryForLog(gameId)) {
            is LibraryRead.Value -> if (result.value.removed) LogRead.Gone else LogRead.Found(result.value.toLog())
            is LibraryRead.Failed ->
                when (result.failure) {
                    LibraryReadFailure.SignedOut -> LogRead.Dropped
                    LibraryReadFailure.NotFound -> LogRead.Gone
                    LibraryReadFailure.Network -> LogRead.Failed(LogProblem.Network)
                    LibraryReadFailure.TooManyRequests -> LogRead.Failed(LogProblem.TooManyRequests)
                    LibraryReadFailure.Unavailable, LibraryReadFailure.Unreadable ->
                        LogRead.Failed(LogProblem.Unavailable)
                }
            LibraryRead.Dropped -> LogRead.Dropped
        }

    override suspend fun save(
        gameId: Long,
        change: LibraryEntryChange,
        draft: GameLogDraft,
    ): LogSave =
        try {
            val saved = repository.saveEntryForLog(gameId, change, draft.saved.version)
            if (saved == null) LogSave.Dropped else LogSave.Saved
        } catch (error: LibraryException) {
            LogSave.Failed(error.problem.toLogProblem())
        }

    private fun LibraryProblem.toLogProblem(): LogProblem =
        when (this) {
            LibraryProblem.Network -> LogProblem.Network
            is LibraryProblem.PreconditionFailed, is LibraryProblem.NotFound -> LogProblem.ChangedElsewhere
            is LibraryProblem.Invalid ->
                when (code) {
                    "invalid_dates" -> LogProblem.FinishBeforeStart
                    "unknown_field" -> LogProblem.OlderServer
                    else -> LogProblem.Refused
                }
            is LibraryProblem.RateLimited -> LogProblem.TooManyRequests
            // A gateway's error without the server's code, and a success that cannot be read, say nothing of the save.
            is LibraryProblem.Unavailable -> if (code == null) LogProblem.Network else LogProblem.Unavailable
            is LibraryProblem.Unknown -> if (status in SUCCESS) LogProblem.Network else LogProblem.Unavailable
            is LibraryProblem.Conflict -> LogProblem.Refused
            LibraryProblem.SessionEnded, LibraryProblem.CursorExpired -> LogProblem.Unavailable
        }

    private companion object {
        val SUCCESS = 200..299
    }
}
