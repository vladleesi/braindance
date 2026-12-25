// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.utils.formatShortDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The devices of the Account page: their order, when one counts as active now, and the day it was last active. */
class AccountDeviceRowsTest {
    private fun devices(
        vararg sessions: DeviceSession,
        now: Instant = Now,
        zone: TimeZone = Utc,
    ) = rowsOf(stateOf(loaded(sessions = sessions.toList())), now = now, zone = zone).devices

    private fun deviceUsed(ago: Duration) = devices(session("d", lastUsed = Now - ago)).single()

    @Test
    fun theCurrentDeviceComesFirstAndTheOthersKeepTheApisOrder() {
        val rows = devices(session("a"), session("b"), session("c", current = true), session("d"))

        assertEquals(listOf("c", "a", "b", "d"), rows.map { it.id })
    }

    @Test
    fun twoCurrentRowsBothComeFirstInTheirOrder() {
        val rows = devices(session("a"), session("b", current = true), session("c"), session("d", current = true))

        assertEquals(listOf("b", "d", "a", "c"), rows.map { it.id })
    }

    @Test
    fun aDeviceUsedJustBeforeTheWindowEndsIsActiveNow() {
        val row = deviceUsed(4.minutes + 59.seconds + 999.milliseconds)

        assertTrue(row.activeNow)
        assertNull(row.lastActiveOn, "an active device names no day")
    }

    @Test
    fun aDeviceUsedExactlyFiveMinutesAgoIsNotActiveAndNamesItsDay() {
        val row = deviceUsed(5.minutes)

        assertFalse(row.activeNow)
        assertEquals(LocalDate(2026, 12, 16), row.lastActiveOn)
    }

    @Test
    fun aDeviceUsedJustAfterTheWindowIsNotActive() {
        val row = deviceUsed(5.minutes + 1.milliseconds)

        assertFalse(row.activeNow)
        assertEquals(LocalDate(2026, 12, 16), row.lastActiveOn)
    }

    @Test
    fun aDeviceUsedJustNowOrInTheFutureIsActiveNow() {
        assertTrue(deviceUsed(0.milliseconds).activeNow)
        assertTrue(devices(session("d", lastUsed = Now + 1.minutes)).single().activeNow, "a clock a little behind")
    }

    @Test
    fun aDeviceNeverUsedIsNeitherActiveNorDated() {
        val row = devices(session("d", lastUsed = null)).single()

        assertFalse(row.activeNow)
        assertNull(row.lastActiveOn)
    }

    @Test
    fun theCurrentDeviceWithAnOldUseIsDatedLikeAnyOther() {
        val row = devices(session("d", current = true, lastUsed = Instant.parse("2026-12-14T12:00:00Z"))).single()

        assertTrue(row.current)
        assertFalse(row.activeNow)
        assertEquals(LocalDate(2026, 12, 14), row.lastActiveOn)
    }

    @Test
    fun anUnknownDeviceHasNoName() {
        val row = devices(session("d", deviceName = null)).single()

        assertNull(row.name)
        assertEquals("d", row.id)
    }

    @Test
    fun theWindowFollowsTheClockItIsGiven() {
        val used = Now - 4.minutes

        assertTrue(devices(session("d", lastUsed = used), now = Now).single().activeNow)
        assertFalse(devices(session("d", lastUsed = used), now = Now + 2.minutes).single().activeNow)
    }

    @Test
    fun theDayIsTheOneInTheZone() {
        val used = Instant.parse("2026-12-05T23:30:00Z")
        val days =
            listOf(0, -12, 1, 14).map { hours ->
                devices(session("d", lastUsed = used), zone = if (hours == 0) Utc else offset(hours))
                    .single()
                    .lastActiveOn
            }

        assertEquals(
            listOf(LocalDate(2026, 12, 5), LocalDate(2026, 12, 5), LocalDate(2026, 12, 6), LocalDate(2026, 12, 6)),
            days,
        )
    }

    @Test
    fun theLastMomentOfTheYearIsTheNextDayInAZoneAheadOfUtc() {
        val used = Instant.parse("2026-12-31T23:59:59Z")

        val later = Instant.parse("2027-02-01T00:00:00Z")

        val day = devices(session("d", lastUsed = used), now = later, zone = offset(1)).single().lastActiveOn

        assertEquals(LocalDate(2027, 1, 1), day)
        assertEquals("Jan 1, 2027", day?.formatShortDate())
    }

    @Test
    fun aLocalMidnightIsThatDay() {
        val used = Instant.parse("2026-12-05T00:00:00Z")

        assertEquals(LocalDate(2026, 12, 5), devices(session("d", lastUsed = used), zone = Utc).single().lastActiveOn)
        assertEquals(
            LocalDate(2026, 12, 5),
            devices(session("d", lastUsed = used), zone = offset(0)).single().lastActiveOn,
        )
    }

    @Test
    fun aDayIsWrittenAsMonthDayAndYear() {
        val used = Instant.parse("2026-12-05T23:30:00Z")

        val day = devices(session("d", lastUsed = used)).single().lastActiveOn

        assertEquals("Dec 5, 2026", day?.formatShortDate())
    }
}
