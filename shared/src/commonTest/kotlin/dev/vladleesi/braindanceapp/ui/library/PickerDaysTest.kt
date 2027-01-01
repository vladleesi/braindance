// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

private const val MILLIS_PER_DAY = 86_400_000L

/** The day a system date picker shows is the day that is stored, since both sides count it at midnight UTC. */
class PickerDaysTest {
    @Test
    fun aDayIsItsMidnightInUtc() {
        assertEquals(0L, LocalDate(1970, 1, 1).toPickerMillis())
        assertEquals(20_454 * MILLIS_PER_DAY, LocalDate(2026, 1, 1).toPickerMillis())
    }

    @Test
    fun everyMomentOfThatUtcDayIsThatDay() {
        val day = LocalDate(2026, 3, 29)
        val midnight = day.toPickerMillis()

        assertEquals(day, pickerDay(midnight))
        assertEquals(day, pickerDay(midnight + MILLIS_PER_DAY - 1))
        assertEquals(LocalDate(2026, 3, 28), pickerDay(midnight - 1))
    }
}
