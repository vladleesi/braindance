// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import java.io.File

/**
 * The database under the app's `databases` directory. Android's backup rules back up only an allowlist that does not
 * include it (`BackupPolicyTest`), so it is in neither cloud backup nor device transfer.
 */
internal class AndroidDatabaseFiles(
    private val context: Context,
) : DatabaseFiles {
    override val path: String get() = context.getDatabasePath(DATABASE_FILE_NAME).absolutePath

    override fun builder(): RoomDatabase.Builder<BraindanceDatabase> =
        Room.databaseBuilder(context, path) { BraindanceDatabaseConstructor.initialize() }

    override fun exists(): Boolean = DATABASE_FILE_SUFFIXES.any { File(path + it).exists() }

    override fun deleteAll() {
        // `delete` answers false for what it could not remove, such as a directory that is not empty. Every file is
        // tried first, and then a file that is left is an error.
        val left = DATABASE_FILE_SUFFIXES.map { File(path + it) }.filter { !it.delete() && it.exists() }
        check(left.isEmpty()) { "A database file could not be deleted." }
    }
}
