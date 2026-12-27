// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import dev.vladleesi.braindanceapp.persistence.BraindanceDatabase
import dev.vladleesi.braindanceapp.persistence.DatabaseFiles
import dev.vladleesi.braindanceapp.persistence.newTestDatabaseFiles
import kotlinx.coroutines.CompletableDeferred

/**
 * Database files whose next opens fail with [failure], as a full disk or a locked device would, or wait for [hold],
 * as a slow disk would. [opens] counts the opens that were tried, failed or not.
 */
internal class FlakyDatabaseFiles(
    private val inner: DatabaseFiles = newTestDatabaseFiles(),
) : DatabaseFiles by inner {
    var failure: Throwable? = null

    /** While set, an open waits for it to complete before it goes on. */
    var hold: CompletableDeferred<Unit>? = null

    var opens = 0
        private set

    /** While set, deleting the files throws it, as a file that cannot be removed would. Nothing is deleted. */
    var deleteFailure: Throwable? = null

    override fun deleteAll() {
        deleteFailure?.let { throw it }
        inner.deleteAll()
    }

    override fun builder(): RoomDatabase.Builder<BraindanceDatabase> =
        inner.builder().addCallback(
            object : RoomDatabase.Callback() {
                override suspend fun onOpen(connection: SQLiteConnection) {
                    opens += 1
                    hold?.await()
                    failure?.let { throw it }
                }
            },
        )
}
