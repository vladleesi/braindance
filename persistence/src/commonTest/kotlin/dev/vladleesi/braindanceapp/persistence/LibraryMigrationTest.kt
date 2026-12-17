// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Version 1 is the baseline: it is created from the schema exported to `persistence/schemas` and then opened by the
 * production builder, which validates it. Every future version adds a real `Migration(n, n + 1)` and a test here that
 * starts from each earlier exported schema, so no player's pending changes are lost to a schema change.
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
}
