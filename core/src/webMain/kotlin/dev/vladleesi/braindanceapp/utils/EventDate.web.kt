// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import kotlin.js.ExperimentalWasmJsInterop

// Each formatter is created in parentheses: the Kotlin/JS compiler reads `new A(b).c(d)` as `new (A(b).c)(d)`.

internal actual fun formatEventDate(
    epochSeconds: Long,
    timeOnly: Boolean,
): String = formatBrowserDate(epochSeconds.toDouble(), timeOnly)

@OptIn(ExperimentalWasmJsInterop::class)
private fun formatBrowserDate(
    epochSeconds: Double,
    timeOnly: Boolean,
): String =
    js(
        """(new Intl.DateTimeFormat(undefined, timeOnly ? {timeStyle: 'short'} :
        {dateStyle: 'medium', timeStyle: 'short'})).format(new Date(epochSeconds * 1000))""",
    )

internal actual fun formatEventDay(epochSeconds: Long): String = formatBrowserDay(epochSeconds.toDouble())

@OptIn(ExperimentalWasmJsInterop::class)
private fun formatBrowserDay(epochSeconds: Double): String =
    js("(new Intl.DateTimeFormat(undefined, {dateStyle: 'medium'})).format(new Date(epochSeconds * 1000))")
