// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** Reads and saves the log of one game in the library. */
interface GameLogs {
    suspend fun read(gameId: Long): LogRead

    /**
     * Saves the fields in [change] to the entry, unless it has changed since [draft] was made from it. The web's server
     * compares versions. The phone compares the fields [draft] changes with its own copy.
     */
    suspend fun save(
        gameId: Long,
        change: LibraryEntryChange,
        draft: GameLogDraft,
    ): LogSave
}
