// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import androidx.room3.useReaderConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vladleesi.braindanceapp.persistence.library.EntryRow
import dev.vladleesi.braindanceapp.persistence.library.SHELF_COLLECTION
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * What only a device can show: the bundled SQLite loads for this device's ABI and is new enough for the library's
 * queries, the database sits where the backup rules leave it out, and a wipe removes every file SQLite keeps.
 */
@RunWith(AndroidJUnit4::class)
class PersistenceDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val files = AndroidDatabaseFiles(context)

    @Before
    @After
    fun clean() {
        files.deleteAll()
    }

    @Test
    fun theDatabaseIsUnderDatabasesWhichTheBackupRulesLeaveOut() {
        assertEquals("databases", File(files.path).parentFile?.name)
        assertEquals(context.getDatabasePath(DATABASE_FILE_NAME).absolutePath, files.path)
    }

    @Test
    fun theBundledSqliteLoadsAndRunsTheLibrarysQueries() =
        runBlocking {
            val database = files.open()
            try {
                database.entries().upsert(
                    EntryRow(1, SHELF_COLLECTION, "playing", null, 1_000, null, null, null, null, 1),
                )
                assertEquals(1, database.entries().countOnShelves())
                database.useReaderConnection { connection ->
                    val version =
                        connection.usePrepared("SELECT sqlite_version()") {
                            it.step()
                            it.getText(0)
                        }
                    val parts = version.split('.').map(String::toInt)
                    assertTrue("SQLite $version is older than 3.25", parts[0] > 3 || parts[1] >= 25)
                    // Row values and window functions: the two features the queries need and old frameworks lack.
                    val rowValue =
                        connection.usePrepared("SELECT (2, 1) > (1, 5)") {
                            it.step()
                            it.getLong(0)
                        }
                    assertEquals(1L, rowValue)
                    val ranked =
                        connection.usePrepared("SELECT ROW_NUMBER() OVER (ORDER BY game_id) FROM entries") {
                            it.step()
                            it.getLong(0)
                        }
                    assertEquals(1L, ranked)
                }
                assertTrue(files.exists())
            } finally {
                database.close()
            }
        }

    @Test
    fun aWipeRemovesTheDatabaseAndEveryFileNextToIt() {
        DATABASE_FILE_SUFFIXES.forEach {
            File(files.path + it).apply {
                parentFile?.mkdirs()
                assertTrue(createNewFile())
            }
        }
        assertTrue(files.exists())

        files.deleteAll()

        DATABASE_FILE_SUFFIXES.forEach { assertFalse("database$it was left behind", File(files.path + it).exists()) }
        assertFalse(files.exists())
        assertNotNull(files.path)
    }
}
