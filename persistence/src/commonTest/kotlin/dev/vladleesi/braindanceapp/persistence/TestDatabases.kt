// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

/** A database location in a temporary directory that no other test uses. */
internal expect fun newTestDatabaseFiles(): DatabaseFiles

/** Deletes the database files and the directory they were in. */
internal expect fun DatabaseFiles.removeEverything()

/** Creates an empty file at [path]. */
internal expect fun createEmptyFile(path: String)

internal expect fun fileExists(path: String): Boolean

/** The directory with the exported schemas of the database. */
internal expect fun schemaDirectory(): String

/** Replaces the file at [path] with bytes that are not a database. */
internal expect fun overwriteWithGarbage(path: String)

/** The directory with the recorded answers of the library API (`recordings/library-sync`). */
internal expect fun recordingsDirectory(): String

/** The client's API contract, `docs/openapi.json`. */
internal expect fun contractFile(): String

/** The text of the file at [path]. */
internal expect fun readTextFile(path: String): String
