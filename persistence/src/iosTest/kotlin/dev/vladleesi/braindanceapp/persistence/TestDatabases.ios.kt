// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.getenv
import kotlin.test.assertTrue

internal actual fun newTestDatabaseFiles(): DatabaseFiles =
    IosDatabaseFiles(NSTemporaryDirectory().trimEnd('/') + "/persistence-test-" + NSUUID().UUIDString)

@OptIn(ExperimentalForeignApi::class)
internal actual fun DatabaseFiles.removeEverything() {
    deleteAll()
    val directory = path.substringBeforeLast('/')
    if (NSFileManager.defaultManager.fileExistsAtPath(directory)) {
        assertTrue(NSFileManager.defaultManager.removeItemAtPath(directory, null))
    }
}

internal actual fun createEmptyFile(path: String) {
    assertTrue(NSFileManager.defaultManager.createFileAtPath(path, null, null))
}

internal actual fun fileExists(path: String): Boolean = NSFileManager.defaultManager.fileExistsAtPath(path)

@OptIn(ExperimentalForeignApi::class)
internal actual fun schemaDirectory(): String =
    checkNotNull(getenv("PERSISTENCE_SCHEMA_DIR")?.toKString()) { "The test task passes the schema directory." }

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal actual fun overwriteWithGarbage(path: String) {
    val garbage = NSString.create(string = "this is not a database ".repeat(400))
    assertTrue(garbage.writeToFile(path, atomically = false, encoding = NSUTF8StringEncoding, error = null))
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun recordingsDirectory(): String =
    checkNotNull(getenv("PERSISTENCE_RECORDINGS_DIR")?.toKString()) { "The test task passes the recordings directory." }

@OptIn(ExperimentalForeignApi::class)
internal actual fun contractFile(): String =
    checkNotNull(getenv("PERSISTENCE_CONTRACT_FILE")?.toKString()) { "The test task passes the contract file." }

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal actual fun readTextFile(path: String): String =
    checkNotNull(NSString.stringWithContentsOfFile(path, encoding = NSUTF8StringEncoding, error = null)) {
        "Cannot read $path"
    }
