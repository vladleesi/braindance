// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Version 1 is the baseline: it is created from the schema exported to `persistence/schemas` and then opened by the
 * production builder, which validates it. Every later version adds a real migration and a test here that starts from
 * each earlier exported schema, so no player's pending changes are lost to a schema change. Version 2 adds a list's
 * visibility on the public profile: tester builds already carry version 1, so the exported 1.json is not changed.
 */
class LibraryMigrationTest {
    @Test
    fun versionOneCreatedFromTheExportedSchemaIsValidForTheProductionBuilder() =
        runTest {
            val files = newTestDatabaseFiles()
            // The builder prepares the directory, which the helper needs.
            files.builder()
            val helper =
                MigrationTestHelper(
                    schemaDirectoryPath = schemaDirectory(),
                    fileName = files.path,
                    driver = BundledSQLiteDriver(),
                    databaseClass = BraindanceDatabase::class,
                    databaseFactory = { BraindanceDatabaseConstructor.initialize() },
                )
            try {
                helper.createDatabase(1).close()

                val database = files.open(StandardTestDispatcher(testScheduler))
                try {
                    assertEquals(0, database.entries().countOnShelves())
                    assertEquals(0, database.pending().count())
                } finally {
                    database.close()
                }
            } finally {
                helper.finished()
                files.removeEverything()
            }
        }

    @Test
    fun versionOneBecomesVersionTwoKeepingEveryRowAndTheUnsyncedChanges() =
        runTest {
            val files = newTestDatabaseFiles()
            files.builder()
            val helper =
                MigrationTestHelper(
                    schemaDirectoryPath = schemaDirectory(),
                    fileName = files.path,
                    driver = BundledSQLiteDriver(),
                    databaseClass = BraindanceDatabase::class,
                    databaseFactory = { BraindanceDatabaseConstructor.initialize() },
                )
            try {
                val old = helper.createDatabase(1)
                // A tester's database: a list the server has, a list only this device made, and the changes waiting.
                old.execSQL(
                    "INSERT INTO lists VALUES ('served', 1, 'Co-op', 'Notes', 1000, 'Co-op', 'Notes', 7, 3)",
                )
                old.execSQL("INSERT INTO lists VALUES ('local', 1, 'Mine', NULL, 2000, NULL, NULL, NULL, 3)")
                old.execSQL(
                    "INSERT INTO pending_changes VALUES ('list', 'local', 'local', NULL, " +
                        "'{\"name\":\"Mine\",\"description\":null}', 0, 2000, 4, NULL, 2, 5000, 9)",
                )
                old.execSQL(
                    "INSERT INTO pending_changes VALUES ('list', 'served', 'served', NULL, " +
                        "'{\"name\":\"Renamed\"}', 0, 3000, 2, 2, 0, 0, 10)",
                )
                old.close()

                val upgraded = helper.runMigrationsAndValidate(2)
                upgraded.close()

                val database = files.open(StandardTestDispatcher(testScheduler))
                try {
                    val served = checkNotNull(database.lists().get("served"))
                    val local = checkNotNull(database.lists().get("local"))
                    assertEquals(
                        listOf(false, false, false, false),
                        listOf(served.isPublic, served.serverIsPublic, local.isPublic, local.serverIsPublic),
                    )
                    assertEquals("Co-op", served.serverName)
                    assertEquals(7L, served.serverVersion)
                    assertEquals(null, local.serverName, "a list the server never saw stays unsent")
                    val waiting = checkNotNull(database.pending().get("list", "served"))
                    assertEquals("""{"name":"Renamed"}""", waiting.fields)
                    assertEquals(2L, waiting.sentRevision)
                    assertEquals(2, waiting.revision)
                    assertEquals(4, checkNotNull(database.pending().get("list", "local")).revision)
                } finally {
                    database.close()
                }
            } finally {
                helper.finished()
                files.removeEverything()
            }
        }
}
