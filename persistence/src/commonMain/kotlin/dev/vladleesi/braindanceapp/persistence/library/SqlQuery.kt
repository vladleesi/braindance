// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.sqlite.SQLiteStatement

/** A query and the values to bind to its `?` marks, in order: each a [Long] or a [String]. */
internal class SqlQuery(
    val sql: String,
    val binds: List<Any>,
) {
    fun bindTo(statement: SQLiteStatement) {
        binds.forEachIndexed { index, value ->
            when (value) {
                is Long -> statement.bindLong(index + 1, value)
                is String -> statement.bindText(index + 1, value)
                else -> error("A query value must be a Long or a String.")
            }
        }
    }
}
