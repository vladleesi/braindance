// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data

import io.github.aakira.napier.Antilog
import io.github.aakira.napier.LogLevel
import io.github.aakira.napier.Napier

/** Every line [block] logs, with the text of the errors and their causes, as a debug build would print it. */
internal suspend fun loggedText(block: suspend () -> Unit): List<String> {
    val lines = mutableListOf<String>()
    val antilog =
        object : Antilog() {
            override fun performLog(
                priority: LogLevel,
                tag: String?,
                throwable: Throwable?,
                message: String?,
            ) {
                lines += "$message ${throwable?.stackTraceToString().orEmpty()}"
            }
        }
    Napier.base(antilog)
    try {
        block()
    } finally {
        Napier.takeLogarithm(antilog)
    }
    return lines
}
