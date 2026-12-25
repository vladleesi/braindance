// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlin.coroutines.CoroutineContext

/**
 * Where the on-device database lives and how it is built on this platform. The file sits in app-private storage that
 * device backups leave out, and it is only ever opened, closed, and deleted through this type.
 */
internal interface DatabaseFiles {
    /** The path of the main database file. */
    val path: String

    /**
     * A builder for the database at [path] on this platform. It creates the directory first and keeps it out of
     * backups.
     */
    fun builder(): RoomDatabase.Builder<BraindanceDatabase>

    /** Whether any of the database's files exist. */
    fun exists(): Boolean

    /**
     * Deletes the database and its write-ahead log, shared-memory and journal files. The database must be closed. It
     * tries every file even when one cannot be deleted, so a failure never leaves more behind than it must, and then
     * throws if any file is left: the caller must not take the data for gone. Both platforms do the same.
     */
    fun deleteAll()
}

/** The names of the files SQLite keeps next to the database, which a wipe must remove with it. */
internal val DATABASE_FILE_SUFFIXES = listOf("", "-wal", "-shm", "-journal")

internal const val DATABASE_FILE_NAME = "braindance.db"

/**
 * Opens the database with the bundled SQLite, which the queries need: row values (3.15) and window functions (3.25)
 * are newer than the SQLite of the oldest Android release this app supports. Queries run on [queryContext], an I/O
 * dispatcher and never the main thread, the same on every platform.
 */
internal fun DatabaseFiles.open(queryContext: CoroutineContext = Dispatchers.IO): BraindanceDatabase =
    builder()
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(queryContext)
        // Only a downgrade, for testers who install an older build. Pending changes are the player's work and are
        // never dropped by any other fallback.
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
