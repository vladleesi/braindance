// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSFilePosixPermissions
import platform.Foundation.NSNumber
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Deleting the database is all or reported (C5-17), as on Android: every file is tried even when one cannot be deleted,
 * and the call throws when any is left. A directory removes recursively on iOS, so the file that cannot be deleted is a
 * directory with a read-only directory in it: the system cannot remove what is inside, and the call fails.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosDatabaseFilesDeleteTest {
    private val manager = NSFileManager.defaultManager
    private val directory = NSTemporaryDirectory().trimEnd('/') + "/persistence-delete-" + NSUUID().UUIDString
    private val files = IosDatabaseFiles(directory)
    private val locked = mutableListOf<String>()

    @AfterTest
    fun cleanUp() {
        locked.forEach { manager.setAttributes(mapOf(NSFilePosixPermissions to NSNumber(int = WRITABLE)), it, null) }
        manager.removeItemAtPath(directory, null)
    }

    /** A directory in place of [suffix] that holds a read-only directory with a file in it. */
    private fun stuck(suffix: String): String {
        val place = files.path + suffix
        val inner = "$place/locked"
        assertTrue(manager.createDirectoryAtPath(inner, true, null, null))
        createEmptyFile("$inner/file")
        assertTrue(manager.setAttributes(mapOf(NSFilePosixPermissions to NSNumber(int = READ_ONLY)), inner, null))
        locked += inner
        return place
    }

    @Test
    fun aFileThatCannotBeDeletedIsReportedAndTheOthersAreGone() {
        files.prepareDirectory()
        createEmptyFile(files.path)
        val wal = stuck("-wal")
        createEmptyFile(files.path + "-shm")
        createEmptyFile(files.path + "-journal")

        val failure = assertFailsWith<IllegalStateException> { files.deleteAll() }

        assertEquals("A database file could not be deleted.", failure.message)
        assertFalse(fileExists(files.path), "the main file is gone")
        assertFalse(fileExists(files.path + "-shm"), "the file after the stuck one is gone")
        assertFalse(fileExists(files.path + "-journal"), "and the last one")
        assertTrue(fileExists(wal), "the stuck one is still there")
    }

    @Test
    fun aFileThatCannotBeDeletedFirstDoesNotKeepTheOnesAfterIt() {
        files.prepareDirectory()
        val main = stuck("")
        createEmptyFile(files.path + "-wal")
        createEmptyFile(files.path + "-shm")

        assertFailsWith<IllegalStateException> { files.deleteAll() }

        assertTrue(fileExists(main))
        assertFalse(fileExists(files.path + "-wal"))
        assertFalse(fileExists(files.path + "-shm"))
    }

    @Test
    fun nothingToDeleteIsNotAnError() {
        files.prepareDirectory()

        files.deleteAll()

        assertFalse(files.exists())
    }

    private companion object {
        const val READ_ONLY = 0x16D
        const val WRITABLE = 0x1ED
    }
}
