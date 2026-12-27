// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.giveaways

import dev.vladleesi.braindanceapp.data.giveaways.GiveawayResponse
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

class GiveawayItemModelTest {
    // A fixed offset, so the day boundaries do not depend on the machine's zone or the time zone database.
    private val zone = UtcOffset(hours = -6).asTimeZone()

    private fun clockAt(
        hour: Int,
        minute: Int,
        day: Int = 24,
    ): Clock {
        val instant = LocalDateTime(2026, 12, day, hour, minute).toInstant(zone)
        return object : Clock {
            override fun now(): Instant = instant
        }
    }

    private fun card(
        endDate: String?,
        clock: Clock,
        timeZone: TimeZone = zone,
    ) = giveaway(endDate).toGiveawayItemModel(clock, timeZone)!!

    @Test
    fun aGiveawayEndingOnTheNextCalendarDayEndsTomorrowFromMidnightToMidnight() {
        for ((hour, minute) in listOf(0 to 0, 12 to 0, 23 to 59)) {
            val model = card("2026-12-25 23:59:00", clockAt(hour, minute))
            assertEquals(true, model.endsTomorrow, "at $hour:$minute")
            assertEquals("1 day", model.endDate, "at $hour:$minute")
        }
    }

    @Test
    fun theFlagTurnsOffAtMidnightWhenTheLastDayBegins() {
        val model = card("2026-12-25 23:59:00", clockAt(0, 0, day = 25))
        assertEquals(false, model.endsTomorrow)
        assertEquals("Ends soon", model.endDate)
    }

    @Test
    fun theFlagStaysOffTwoDaysAheadAndTurnsOnAtMidnight() {
        val model = card("2026-12-25 23:59:00", clockAt(23, 59, day = 23))
        assertEquals(false, model.endsTomorrow)
        assertEquals("2 days", model.endDate)
        assertEquals(true, card("2026-12-25 23:59:00", clockAt(0, 0, day = 24)).endsTomorrow)
    }

    @Test
    fun theDayIsCountedInTheZoneTheCardUses() {
        // 23:30 on Dec 24 at UTC-6 is already Dec 25 at UTC+2, so the giveaway ends today there, not tomorrow.
        val instant = LocalDateTime(2026, 12, 24, 23, 30).toInstant(zone)
        val clock =
            object : Clock {
                override fun now(): Instant = instant
            }
        val east = UtcOffset(hours = 2).asTimeZone()
        assertEquals(true, card("2026-12-25 23:59:00", clock, zone).endsTomorrow)
        assertEquals(false, card("2026-12-25 23:59:00", clock, east).endsTomorrow)
    }

    @Test
    fun aGiveawayThatEndsTodayHasPassedOrHasNoEndDateDoesNotEndTomorrow() {
        val clock = clockAt(10, 0)
        for (endDate in listOf("2026-12-24 23:59:00", "2026-12-20 23:59:00", "N/A", "", "soon", null)) {
            assertEquals(false, card(endDate, clock).endsTomorrow, "end date $endDate")
        }
        assertEquals("", card(null, clock).endDate)
        assertEquals("", card("2027-02-01 00:00:00", clock).endDate)
    }

    private fun giveaway(endDate: String?) =
        GiveawayResponse(
            id = 1,
            title = "Sample",
            worth = "$4.99",
            thumbnail = null,
            image = null,
            description = null,
            instructions = null,
            openGiveawayUrl = null,
            publishedDate = "2026-11-01 10:00:00",
            type = "Game",
            platforms = "PC",
            endDate = endDate,
            users = 0,
            status = "Active",
            gamerpowerUrl = null,
            openGiveaway = null,
        )
}
