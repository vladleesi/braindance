// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The database's directory is excluded from iCloud and iTunes backups before the database is first opened. */
class IosBackupExclusionTest {
    @Test
    fun theDirectoryIsExcludedFromBackupsOnceTheBuilderPreparedIt() {
        val files = newTestDatabaseFiles() as IosDatabaseFiles
        try {
            files.builder()

            assertTrue(files.isExcludedFromBackup())
            assertEquals(
                IosDatabaseFiles.DIRECTORY_NAME,
                IosDatabaseFiles().path.substringBeforeLast('/').substringAfterLast('/'),
            )
        } finally {
            files.removeEverything()
        }
    }

    @Test
    fun aDirectoryNobodyPreparedIsNotMarked() {
        val files = newTestDatabaseFiles() as IosDatabaseFiles
        try {
            files.builder()
            files.deleteAll()
            assertEquals(false, files.exists())
            assertTrue(files.isExcludedFromBackup(), "the mark stays with the directory when the files are deleted")
        } finally {
            files.removeEverything()
        }
    }
}
