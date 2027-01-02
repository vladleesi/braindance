// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.GameLogDraft
import dev.vladleesi.braindanceapp.data.library.GameLogs
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LogRead
import dev.vladleesi.braindanceapp.data.library.LogSave

/** Answers the editor as a test scripts it, and keeps what it was asked to save. */
internal class FakeGameLogs(
    var stored: GameLog,
) : GameLogs {
    var readAnswer: (GameLog) -> LogRead = { LogRead.Found(it) }
    var saveAnswer: LogSave = LogSave.Saved
    val saves = mutableListOf<LibraryEntryChange>()

    override suspend fun read(gameId: Long): LogRead = readAnswer(stored)

    override suspend fun save(
        gameId: Long,
        change: LibraryEntryChange,
        draft: GameLogDraft,
    ): LogSave {
        saves += change
        return saveAnswer
    }
}
