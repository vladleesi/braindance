// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Deleting the database is all or reported (C5-17): every file is tried even when one cannot be deleted, and the call
 * throws when any is left, so that nobody takes the data for gone. Android's `File.delete` answers false for a
 * directory that is not empty, which stands in for a file that cannot be removed.
 */
@RunWith(AndroidJUnit4::class)
class AndroidDatabaseFilesDeleteTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val files = AndroidDatabaseFiles(context)

    private fun stuck(suffix: String): File =
        File(files.path + suffix).also {
            it.mkdirs()
            File(it, "inner").writeText("kept")
        }

    @Before
    @After
    fun clean() {
        DATABASE_FILE_SUFFIXES.forEach { File(files.path + it).deleteRecursively() }
    }

    @Test
    fun aFileThatCannotBeDeletedIsReportedAndTheOthersAreGone() {
        File(files.path).apply { parentFile?.mkdirs() }.writeText("main")
        val wal = stuck("-wal")
        File(files.path + "-shm").writeText("shm")
        File(files.path + "-journal").writeText("journal")

        val failure = assertThrows(IllegalStateException::class.java) { files.deleteAll() }

        assertEquals("A database file could not be deleted.", failure.message)
        assertFalse("the main file is gone", File(files.path).exists())
        assertFalse("the file after the stuck one is gone", File(files.path + "-shm").exists())
        assertFalse("and the last one", File(files.path + "-journal").exists())
        assertTrue("the stuck one is still there", wal.exists())
    }

    @Test
    fun aFileThatCannotBeDeletedFirstDoesNotKeepTheOnesAfterIt() {
        val main = stuck("")
        File(files.path + "-wal").writeText("wal")
        File(files.path + "-shm").writeText("shm")

        assertThrows(IllegalStateException::class.java) { files.deleteAll() }

        assertTrue(main.exists())
        assertFalse(File(files.path + "-wal").exists())
        assertFalse(File(files.path + "-shm").exists())
    }

    @Test
    fun nothingToDeleteIsNotAnError() {
        files.deleteAll()

        assertFalse(files.exists())
    }
}
