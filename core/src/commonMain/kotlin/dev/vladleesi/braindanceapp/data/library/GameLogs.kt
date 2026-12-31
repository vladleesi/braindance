// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** Reads and saves the log of one game in the library. */
interface GameLogs {
    suspend fun read(gameId: Long): LogRead

    /** Saves the fields in [change] to the entry, if it is still at [version]. */
    suspend fun save(
        gameId: Long,
        change: LibraryEntryChange,
        version: Long,
    ): LogSave
}
