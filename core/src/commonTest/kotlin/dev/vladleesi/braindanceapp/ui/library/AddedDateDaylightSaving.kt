// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.utils.dayIn
import dev.vladleesi.braindanceapp.utils.formatDateOmittingThisYear
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.assertEquals
import kotlin.time.Instant

/**
 * The days of an added date on either side of a daylight saving change, in the named zones [newYork] and [sydney]. The
 * zones come from the caller because Kotlin/JS has no time zone database: the JVM and iOS tests that call this pass
 * `TimeZone.of`, and the fixed offsets of [AddedDateZonesTest] cover the same days on JS.
 *
 * Each instant is one where the offset after the change and the offset before it give another day, so a zone that
 * ignored the change, or took it from the wrong side, would fail.
 */
internal fun assertDaylightSavingDays(
    newYork: TimeZone,
    sydney: TimeZone,
) {
    fun day(
        moment: String,
        zone: TimeZone,
    ): LocalDate = Instant.parse(moment).dayIn(zone)

    // New York went forward at 2026-03-08T07:00Z (02:00 EST to 03:00 EDT) and back at 2026-11-01T06:00Z.
    assertEquals(LocalDate(2026, 3, 7), day("2026-03-08T04:30:00.123456Z", newYork), "before spring forward, EST (-5)")
    assertEquals(LocalDate(2026, 3, 9), day("2026-03-09T04:30:00Z", newYork), "after spring forward, EDT (-4)")
    assertEquals(LocalDate(2026, 11, 1), day("2026-11-02T04:30:00Z", newYork), "after falling back, EST (-5)")
    assertEquals(LocalDate(2026, 11, 1), day("2026-11-01T04:30:00Z", newYork), "before falling back, EDT (-4)")

    // Sydney is on summer time (+11) at the turn of the year, and the fixed +10 would still be in 2026.
    val newYear = day("2026-12-31T13:30:00Z", sydney)
    assertEquals(LocalDate(2027, 1, 1), newYear, "Sydney, AEDT (+11)")
    assertEquals("Jan 1, 2027", newYear.formatDateOmittingThisYear(day("2026-12-31T12:00:00Z", sydney)), "year rule")
    assertEquals(LocalDate(2026, 7, 1), day("2026-06-30T14:30:00Z", sydney), "Sydney in winter, AEST (+10)")
}
