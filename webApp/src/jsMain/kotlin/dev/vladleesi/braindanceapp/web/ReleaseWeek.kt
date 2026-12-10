// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlin.js.Date
import kotlin.js.JsExport
import kotlin.js.dateLocaleOptions

/** A day of the week Releases shows: its short name such as "Mon", its one-letter name, and its day of the month. */
@JsExport
class CalendarDay internal constructor(
    val weekday: String,
    val narrowWeekday: String,
    val dayOfMonth: Int,
    val today: Boolean,
)

/**
 * This week, Monday first, as the Releases preview draws it, and today's month as the browser's language writes it,
 * such as "December 2026". The calendar has no releases yet, so the week carries only its dates.
 */
@JsExport
class ReleaseWeek internal constructor(
    val month: String,
    val days: Array<CalendarDay>,
)

/** How the browser names months and weekdays in its language. Tests replace it. */
internal interface CalendarNames {
    fun month(date: LocalDate): String

    fun weekday(
        date: LocalDate,
        narrow: Boolean,
    ): String
}

internal object BrowserCalendarNames : CalendarNames {
    override fun month(date: LocalDate): String =
        date.toBrowserDate().toLocaleDateString(
            emptyArray(),
            dateLocaleOptions {
                month = "long"
                year = "numeric"
            },
        )

    override fun weekday(
        date: LocalDate,
        narrow: Boolean,
    ): String =
        date.toBrowserDate().toLocaleDateString(
            emptyArray(),
            dateLocaleOptions { weekday = if (narrow) "narrow" else "short" },
        )

    private fun LocalDate.toBrowserDate(): Date = Date(year, month.number - 1, day)
}

internal fun releaseWeek(
    today: LocalDate,
    names: CalendarNames = BrowserCalendarNames,
): ReleaseWeek {
    val monday = today.minus(today.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
    val days =
        (0 until DAYS_IN_WEEK).map { offset ->
            val date = monday.plus(offset, DateTimeUnit.DAY)
            CalendarDay(
                weekday = names.weekday(date, narrow = false),
                narrowWeekday = names.weekday(date, narrow = true),
                dayOfMonth = date.day,
                today = date == today,
            )
        }
    return ReleaseWeek(names.month(today), days.toTypedArray())
}

private const val DAYS_IN_WEEK = 7
