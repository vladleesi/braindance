// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import androidx.sqlite.SQLiteException

private const val SQLITE_CORRUPT = 11
private const val SQLITE_NOTADB = 26
private const val PRIMARY_CODE_MASK = 0xFF
private val CODE_IN_MESSAGE = Regex("^Error code: (\\d+)")

/**
 * The SQLite result code a failure carries, or null. The bundled driver puts it in the message of its exception as
 * `Error code: N, message: ...`, where N may have extended bits above the primary code in its low byte.
 */
internal fun sqliteCode(error: Throwable): Int? =
    generateSequence(error) { it.cause }
        .filterIsInstance<SQLiteException>()
        .firstNotNullOfOrNull {
            CODE_IN_MESSAGE
                .find(it.message.orEmpty())
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
        }

/**
 * Whether the file is damaged beyond use (`SQLITE_CORRUPT` or `SQLITE_NOTADB`). Everything else that stops a database
 * from opening, such as a full disk, a busy file, or a device that is not unlocked yet, may pass, so the file and the
 * player's pending changes in it are kept. Only the message's text tells the driver's errors apart, so a change of its
 * wording would make damage look temporary: the files stay and reads fail, and nothing is lost silently.
 */
internal fun isCorruption(error: Throwable): Boolean =
    sqliteCode(error)?.and(PRIMARY_CODE_MASK).let { it == SQLITE_CORRUPT || it == SQLITE_NOTADB }
