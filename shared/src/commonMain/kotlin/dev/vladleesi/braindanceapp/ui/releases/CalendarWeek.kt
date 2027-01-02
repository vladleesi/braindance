// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.releases

import androidx.compose.runtime.Immutable
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

private const val DAYS_IN_WEEK = 7

/** The week Releases shows: its [days], Monday first, and a day of the month it is [shownFor]. */
@Immutable
internal data class CalendarWeek(
    val shownFor: LocalDate,
    val days: List<LocalDate>,
)

/**
 * The week that holds [today], or with [monthsAway] the week that holds that month's 1st, which may start in the month
 * before. Months are counted from the 1st, so the 31st never skips one. The web has the same rules in
 * `webApp/src/app/components/browse/releaseWeek.ts`.
 */
internal fun calendarWeek(
    today: LocalDate,
    monthsAway: Int = 0,
): CalendarWeek {
    val firstOfMonth = LocalDate(today.year, today.month, 1)
    val shown = if (monthsAway == 0) today else firstOfMonth.plus(monthsAway, DateTimeUnit.MONTH)
    val monday = shown.minus(shown.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
    return CalendarWeek(shownFor = shown, days = List(DAYS_IN_WEEK) { monday.plus(it, DateTimeUnit.DAY) })
}
