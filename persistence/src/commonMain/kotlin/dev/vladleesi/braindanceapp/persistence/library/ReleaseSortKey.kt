// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * The last day of the release period that starts on [start], which is how the server sorts releases: a day is itself,
 * and a month, quarter, or year ends on its last day. Null for a date or precision this app does not know.
 */
internal fun releaseEnd(
    start: String,
    precision: String,
): String? {
    val date = runCatching { LocalDate.parse(start) }.getOrNull() ?: return null
    val (firstMonth, months) =
        when (precision) {
            "day" -> return date.toString()
            "month" -> (date.month.ordinal + 1) to 1
            "quarter" -> (date.month.ordinal / QUARTER_MONTHS * QUARTER_MONTHS + 1) to QUARTER_MONTHS
            "year" -> 1 to YEAR_MONTHS
            else -> return null
        }
    val first = LocalDate(date.year, firstMonth, 1)
    return first.plus(DatePeriod(months = months)).plus(DatePeriod(days = -1)).toString()
}

private const val QUARTER_MONTHS = 3
private const val YEAR_MONTHS = 12
