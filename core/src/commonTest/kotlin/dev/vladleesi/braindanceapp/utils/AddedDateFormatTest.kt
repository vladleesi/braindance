// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import dev.vladleesi.braindanceapp.ui.account.offset
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The two ways a game's added date is written: long, always with its year, and short, with it only when it differs. */
class AddedDateFormatTest {
    private val today = LocalDate(2026, 12, 16)

    @Test
    fun theLongDateAlwaysHasItsYear() {
        assertEquals("Dec 14, 2026", LocalDate(2026, 12, 14).formatShortDate())
        assertEquals("Jan 1, 2027", LocalDate(2027, 1, 1).formatShortDate())
        assertEquals("Mar 5, 2019", LocalDate(2019, 3, 5).formatShortDate())
    }

    @Test
    fun theShortDateDropsTheYearOnlyInTheYearOfToday() {
        assertEquals("Dec 14", LocalDate(2026, 12, 14).formatDateOmittingThisYear(today))
        assertEquals("Jan 1", LocalDate(2026, 1, 1).formatDateOmittingThisYear(today), "no zero padding")
        assertEquals("Dec 31", LocalDate(2026, 12, 31).formatDateOmittingThisYear(today))
        assertEquals("Dec 14, 2025", LocalDate(2025, 12, 14).formatDateOmittingThisYear(today))
        assertEquals("Jan 1, 2027", LocalDate(2027, 1, 1).formatDateOmittingThisYear(today))
    }

    @Test
    fun theYearRuleFollowsTheDayInTheDeviceZoneAtTheTurnOfTheYear() {
        val addedAt = Instant.parse("2026-12-31T23:30:00Z")
        val inUtcPlusOne = addedAt.toLocalDateTime(offset(1)).date
        assertEquals("Jan 1, 2027", inUtcPlusOne.formatDateOmittingThisYear(today), "the new year, so it has its year")
        assertEquals("Dec 31", addedAt.toLocalDateTime(offset(0)).date.formatDateOmittingThisYear(today))
        assertEquals("Dec 31", addedAt.toLocalDateTime(offset(-5)).date.formatDateOmittingThisYear(today))
    }

    @Test
    fun todayInTheNewYearGivesAYearAgoItsYearAndTheNewYearNone() {
        val newYear = LocalDate(2027, 1, 1)
        assertEquals("Dec 31, 2026", LocalDate(2026, 12, 31).formatDateOmittingThisYear(newYear))
        assertEquals("Jan 1", newYear.formatDateOmittingThisYear(newYear))
    }
}
