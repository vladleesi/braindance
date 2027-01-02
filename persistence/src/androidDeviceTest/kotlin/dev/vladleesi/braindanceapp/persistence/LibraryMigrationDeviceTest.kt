// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * An update of the app on a device: the database the last release wrote, with a change still waiting, opens in this
 * build. Every row stays, and the feed is read from its start again, which brings the fields the old build dropped.
 */
@RunWith(AndroidJUnit4::class)
class LibraryMigrationDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val files = AndroidDatabaseFiles(instrumentation.targetContext)
    private val helper =
        MigrationTestHelper(
            instrumentation = instrumentation,
            file = File(files.path),
            driver = BundledSQLiteDriver(),
            databaseClass = BraindanceDatabase::class,
        )

    @Before
    fun clean() {
        files.deleteAll()
        File(files.path).parentFile?.mkdirs()
    }

    @After
    fun remove() {
        files.deleteAll()
    }

    @Test
    fun versionTwoBecomesVersionThreeKeepingTheRowsAndTheWaitingChange() =
        runBlocking {
            val old = helper.createDatabase(2)
            old.execSQL(
                "INSERT INTO sync_state VALUES (1, 'user-a', 'c-9', 4, 0, 1, 5000, 5000, NULL, NULL, NULL, NULL, " +
                    "NULL, NULL, 12, 0, NULL, NULL)",
            )
            old.execSQL(
                "INSERT INTO entries VALUES (7, 1, 'playing', '{\"notes\":\"Mine\"}', 1000, " +
                    "'playing', NULL, 1000, 3, 4)",
            )
            old.execSQL(
                "INSERT INTO pending_changes VALUES ('entry', '7', NULL, 7, '{\"notes\":\"Mine\"}', 0, 3000, 2, 2, " +
                    "3, 9000, 11)",
            )
            old.close()

            helper.runMigrationsAndValidate(3).close()

            val database = files.open()
            try {
                val sync = checkNotNull(database.syncState().get())
                assertEquals(null, sync.cursor)
                assertEquals(true, sync.resyncing)
                assertEquals(5, sync.generation)
                assertEquals(true, sync.firstSyncDone)
                assertEquals("""{"notes":"Mine"}""", checkNotNull(database.entries().get(7)).fields)
                val waiting = checkNotNull(database.pending().get("entry", "7"))
                assertEquals("""{"notes":"Mine"}""", waiting.fields)
                assertEquals(9000L, waiting.nextAttemptAt)
                assertEquals(null, waiting.fieldTimes)
            } finally {
                database.close()
            }
        }
}
