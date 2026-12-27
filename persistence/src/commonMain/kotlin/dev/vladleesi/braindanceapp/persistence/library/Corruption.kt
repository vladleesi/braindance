// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.sqlite.SQLiteException

/**
 * SQLite's primary result code for a malformed database file: the file is a database, but its pages do not agree.
 * See [SQLITE_CORRUPT](https://www.sqlite.org/rescode.html#corrupt).
 */
private const val SQLITE_CORRUPT = 11

/**
 * SQLite's primary result code for a file that is not a database at all, such as a truncated or overwritten one. See
 * [SQLITE_NOTADB](https://www.sqlite.org/rescode.html#notadb).
 */
private const val SQLITE_NOTADB = 26

/**
 * Selects the primary result code from a code that may carry an extended one. SQLite keeps the primary code in the low
 * 8 bits and adds detail above them, so `SQLITE_CORRUPT_VTAB` (267) still answers to 11 once masked. See "Primary
 * Result Codes versus Extended Result Codes" at
 * https://www.sqlite.org/rescode.html#primary_result_codes_versus_extended_result_codes.
 */
private const val PRIMARY_CODE_MASK = 0xFF

/**
 * Reads the code from the driver's message. The bundled driver reports it only as the text
 * `Error code: N, message: ...` in its exception's message, so the leading number is parsed out of that.
 */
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
