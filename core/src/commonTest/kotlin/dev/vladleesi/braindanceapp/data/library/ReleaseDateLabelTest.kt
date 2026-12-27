// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** A release date reads as exactly as it is known, the same on the phone and on the web (A6). */
class ReleaseDateLabelTest {
    private fun label(
        date: String,
        precision: ReleasePrecision,
    ) = ReleaseDate(LocalDate.parse(date), precision).label()

    @Test
    fun aDayReadsAsAShortDate() {
        assertEquals("Oct 29, 2026", label("2026-10-29", ReleasePrecision.Day))
        assertEquals("Jan 1, 2027", label("2027-01-01", ReleasePrecision.Day))
    }

    @Test
    fun aMonthReadsAsMonthAndYear() {
        assertEquals("Oct 2026", label("2026-10-01", ReleasePrecision.Month))
        assertEquals("Jan 2027", label("2027-01-01", ReleasePrecision.Month))
    }

    @Test
    fun aQuarterReadsAsItsNumberAndYearForEveryQuarter() {
        assertEquals("Q1 2026", label("2026-01-01", ReleasePrecision.Quarter))
        assertEquals("Q2 2026", label("2026-04-01", ReleasePrecision.Quarter))
        assertEquals("Q3 2026", label("2026-07-01", ReleasePrecision.Quarter))
        assertEquals("Q4 2026", label("2026-10-01", ReleasePrecision.Quarter))
    }

    @Test
    fun aYearReadsAsTheYear() {
        assertEquals("2026", label("2026-01-01", ReleasePrecision.Year))
    }
}
