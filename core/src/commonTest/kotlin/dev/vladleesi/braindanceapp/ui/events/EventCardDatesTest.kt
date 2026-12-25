// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.events

import dev.vladleesi.braindanceapp.data.games.Cover
import dev.vladleesi.braindanceapp.data.games.GamingEvent
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.utils.formatEventDay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class EventCardDatesTest {
    // 10:00 in the system zone, which the cards also use, so "the same day" holds wherever the test runs.
    private val start =
        LocalDateTime(2026, 6, 15, 10, 0).toInstant(TimeZone.currentSystemDefault()).epochSeconds
    private val clock =
        object : Clock {
            override fun now(): Instant = Instant.fromEpochSeconds(start - 1.days.inWholeSeconds)
        }

    private suspend fun card(end: Long?): EventCardModel {
        val feed = flowOf(SectionState.Success(listOf(GamingEvent(1, "Show", start, end))))
        return (eventCards(feed, clock).first() as SectionState.Success).items.single()
    }

    @Test
    fun anEventThatEndsTheSameDayHasOneDayAndATimeRange() =
        runTest {
            val card = card(end = start + 1.hours.inWholeSeconds)
            assertEquals(formatEventDay(start), card.startDay)
            assertNull(card.endDay)
            assertNotNull(card.endTime)
        }

    @Test
    fun anEventThatEndsAnotherDayHasTwoDaysAndNoEndTime() =
        runTest {
            val end = start + 2.days.inWholeSeconds
            val card = card(end)
            assertEquals(formatEventDay(end), card.endDay)
            assertNull(card.endTime)
        }

    @Test
    fun anEventWithoutAnEndHasOnlyAStart() =
        runTest {
            val card = card(end = null)
            assertNull(card.endDay)
            assertNull(card.endTime)
            assertEquals(false, card.startTime.isEmpty())
        }

    // Owner 2026-12-21: event images always load at the largest size IGDB serves.
    @Test
    fun aCardLoadsTheLogoAtItsOriginalSize() =
        runTest {
            val logo = Cover(id = 1, url = "//images.igdb.com/igdb/image/upload/t_thumb/el17u.jpg")
            val feed = flowOf(SectionState.Success(listOf(GamingEvent(1, "Show", start, null, logo = logo))))
            val card = (eventCards(feed, clock).first() as SectionState.Success).items.single()
            assertEquals("https://images.igdb.com/igdb/image/upload/t_original/el17u.webp", card.logoUrl)
        }
}
