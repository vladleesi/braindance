// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.releases

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The week Releases shows, by the rules of the web's releaseWeek.ts. */
class CalendarWeekTest {
    @Test
    fun thisWeekRunsFromMondayToSundayAroundToday() {
        val week = calendarWeek(LocalDate(2026, 12, 27))

        assertEquals(LocalDate(2026, 12, 27), week.shownFor)
        assertEquals((21..27).map { LocalDate(2026, 12, it) }, week.days)
    }

    @Test
    fun anotherMonthShowsTheWeekOfIts1stWhichMayStartInTheMonthBefore() {
        val week = calendarWeek(LocalDate(2026, 12, 27), monthsAway = 1)

        assertEquals(LocalDate(2027, 1, 1), week.shownFor)
        assertEquals(LocalDate(2026, 12, 28), week.days.first())
        assertEquals(LocalDate(2027, 1, 3), week.days.last())
    }

    @Test
    fun the31stNeverSkipsAMonth() {
        val end = LocalDate(2027, 1, 31)

        assertEquals(LocalDate(2027, 2, 1), calendarWeek(end, monthsAway = 1).shownFor)
        assertEquals(LocalDate(2026, 12, 1), calendarWeek(end, monthsAway = -1).shownFor)
    }
}
