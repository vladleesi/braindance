// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.utils.currentLocalDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

private val TODAY = LocalDate(2026, 12, 30)

class LogDatesTest {
    private fun problem(
        startedOn: String?,
        finishedOn: String?,
    ) = LogDates.problem(startedOn, finishedOn, TODAY)

    @Test
    fun bothDatesAreOptional() {
        assertNull(problem(null, null))
        assertNull(problem("2026-12-01", null))
        assertNull(problem(null, "2026-12-01"))
    }

    @Test
    fun theFinishMayBeTheStartsDayAndNotBeforeIt() {
        assertNull(problem("2026-12-01", "2026-12-01"))
        assertEquals(LogProblem.FinishBeforeStart, problem("2026-12-02", "2026-12-01"))
    }

    @Test
    fun aDateStandsFrom1970ToToday() {
        assertNull(problem("1970-01-01", "2026-12-30"))
        assertEquals(LogProblem.StartOutOfRange, problem("1969-12-31", null))
        assertEquals(LogProblem.StartOutOfRange, problem("2026-12-31", null))
        assertEquals(LogProblem.FinishOutOfRange, problem(null, "2026-12-31"))
        assertEquals(LogProblem.FinishOutOfRange, problem(null, "20261-01-01"))
    }

    @Test
    fun todayIsTheDayOnThePlayersDeviceOnBothSidesOfMidnight() {
        val moment =
            object : Clock {
                override fun now() = Instant.parse("2026-12-30T10:30:00Z")
            }
        for ((hours, day) in listOf(-11 to "2026-12-29", 14 to "2026-12-31")) {
            val today = currentLocalDate(moment, UtcOffset(hours = hours).asTimeZone())

            assertNull(LogDates.problem(day, day, today), day)
            val next = LocalDate.fromEpochDays(today.toEpochDays() + 1).toString()
            assertEquals(LogProblem.StartOutOfRange, LogDates.problem(next, null, today), next)
            val draft = GameLogDraft(GameLog(version = 1)).edit { copy(finishedOn = day) }
            assertEquals("\"$day\"", draft.change()?.finishedOn.toString(), "the day picked is the day sent")
        }
    }
}
