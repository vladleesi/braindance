// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence

import androidx.room3.Room
import androidx.room3.RoomDatabase
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import kotlin.coroutines.CoroutineContext

/**
 * The database in a directory of its own under Application Support, excluded from iCloud and iTunes backups. File
 * protection stays at the iOS default, which keeps the files unreadable until the device is first unlocked.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosDatabaseFiles(
    directoryOverride: String? = null,
) : DatabaseFiles {
    // The directory is looked up, and made if it is missing, on first use and not when this is built, which is when the
    // app starts.
    private val directory: String by lazy {
        directoryOverride ?: (applicationSupportDirectory() + "/" + DIRECTORY_NAME)
    }

    override val path: String get() = "$directory/$DATABASE_FILE_NAME"

    override val queryContext: CoroutineContext get() = Dispatchers.IO

    override fun builder(): RoomDatabase.Builder<BraindanceDatabase> {
        prepareDirectory()
        return Room.databaseBuilder(path) { BraindanceDatabaseConstructor.initialize() }
    }

    override fun exists(): Boolean =
        DATABASE_FILE_SUFFIXES.any {
            NSFileManager.defaultManager.fileExistsAtPath(
                path + it,
            )
        }

    override fun deleteAll() {
        // Every file is tried before the first failure is reported, so that one that cannot be deleted does not leave
        // the files after it behind, as on Android.
        val failed =
            DATABASE_FILE_SUFFIXES.count { suffix ->
                val file = path + suffix
                NSFileManager.defaultManager.fileExistsAtPath(file) &&
                    memScoped {
                        val error = alloc<ObjCObjectVar<NSError?>>()
                        !NSFileManager.defaultManager.removeItemAtPath(file, error.ptr)
                    }
            }
        check(failed == 0) { "A database file could not be deleted." }
    }

    /** Creates the directory when it is missing and marks it as excluded from backups before the first open. */
    fun prepareDirectory() {
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            val created =
                NSFileManager.defaultManager.createDirectoryAtPath(
                    directory,
                    withIntermediateDirectories = true,
                    attributes = null,
                    error = error.ptr,
                )
            check(created) { "The database directory could not be created." }
            val excluded =
                NSURL
                    .fileURLWithPath(directory, isDirectory = true)
                    .setResourceValue(NSNumber(bool = true), forKey = NSURLIsExcludedFromBackupKey, error = error.ptr)
            check(excluded) { "The database directory could not be excluded from backups." }
        }
    }

    /** Whether the directory is excluded from backups, for tests. */
    fun isExcludedFromBackup(): Boolean =
        memScoped {
            val value = alloc<ObjCObjectVar<Any?>>()
            val error = alloc<ObjCObjectVar<NSError?>>()
            val read =
                NSURL
                    .fileURLWithPath(directory, isDirectory = true)
                    .getResourceValue(value.ptr, forKey = NSURLIsExcludedFromBackupKey, error = error.ptr)
            read && (value.value as? NSNumber)?.boolValue == true
        }

    companion object {
        const val DIRECTORY_NAME = "persistence"
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun applicationSupportDirectory(): String =
    memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        val url =
            NSFileManager.defaultManager.URLForDirectory(
                NSApplicationSupportDirectory,
                inDomain = NSUserDomainMask,
                appropriateForURL = null,
                create = true,
                error = error.ptr,
            )
        checkNotNull(url?.path) { "Application Support is not available." }
    }
