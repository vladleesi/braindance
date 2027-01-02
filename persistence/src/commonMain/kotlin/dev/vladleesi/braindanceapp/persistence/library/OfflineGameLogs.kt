// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameLogDraft
import dev.vladleesi.braindanceapp.data.library.GameLogs
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LogRead
import dev.vladleesi.braindanceapp.data.library.LogSave

/**
 * A game's log on the phone: read from the device's copy and saved to it, so it works without a connection. What was
 * saved goes to the server with the next sync.
 */
internal class OfflineGameLogs(
    private val library: OfflineLibraryRepository,
) : GameLogs {
    override suspend fun read(gameId: Long): LogRead = library.readLog(gameId)

    /**
     * Each field is merged by the time it was changed, so there is no version to check against. What is checked is the
     * device's own copy: a newer value it holds for a field being changed is not saved over.
     */
    override suspend fun save(
        gameId: Long,
        change: LibraryEntryChange,
        draft: GameLogDraft,
    ): LogSave = library.saveLog(gameId, change, draft::replacesUnseen)
}
