// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.events

import dev.vladleesi.braindanceapp.data.games.Cover
import dev.vladleesi.braindanceapp.data.games.GamingEvent
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.utils.formatEventDay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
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

    private suspend fun isoDay(
        start: Long,
        zone: TimeZone,
        end: Long? = null,
    ): String {
        val feed = flowOf(SectionState.Success(listOf(GamingEvent(1, "Show", start, end))))
        val card = (eventCards(feed, clock) { zone }.first() as SectionState.Success).items.single()
        return card.startDateIso
    }

    @Test
    fun theStartDateIsTheCalendarDayInTheCardsZoneAroundMidnight() =
        runTest {
            val west = UtcOffset(hours = -6).asTimeZone()
            val east = UtcOffset(hours = 2).asTimeZone()
            val justBeforeMidnight = LocalDateTime(2026, 12, 13, 23, 59, 30).toInstant(west).epochSeconds
            val justAfterMidnight = LocalDateTime(2026, 12, 14, 0, 0, 30).toInstant(west).epochSeconds
            assertEquals("2026-12-13", isoDay(justBeforeMidnight, west))
            assertEquals("2026-12-14", isoDay(justAfterMidnight, west))
            // The same instants read in another zone are another day, never the UTC date.
            assertEquals("2026-12-14", isoDay(justBeforeMidnight, east))
            assertEquals("2026-12-05", isoDay(LocalDateTime(2026, 12, 5, 7, 0).toInstant(west).epochSeconds, west))
            // A multi-day event is dated by its start day, not by the day it ends.
            val end = LocalDateTime(2026, 12, 15, 9, 0).toInstant(west).epochSeconds
            assertEquals("2026-12-13", isoDay(justBeforeMidnight, west, end))
        }

    @Test
    fun theZoneIsReadAgainOnEveryEmission() =
        runTest {
            val west = UtcOffset(hours = -6).asTimeZone()
            val east = UtcOffset(hours = 14).asTimeZone()
            // 10:00 in the west, which is Jun 16, 00:00 in the east.
            val event = LocalDateTime(2026, 6, 15, 10, 0).toInstant(west).epochSeconds
            val dayClock =
                object : Clock {
                    override fun now(): Instant = Instant.fromEpochSeconds(event - 1.days.inWholeSeconds)
                }
            var zone = west
            val feed = MutableSharedFlow<SectionState<GamingEvent>>(replay = 1)
            val cards = mutableListOf<EventCardModel>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                eventCards(feed, dayClock) { zone }.collect { cards += (it as SectionState.Success).items.single() }
            }
            feed.emit(SectionState.Success(listOf(GamingEvent(1, "Show", event, null))))
            zone = east
            feed.emit(SectionState.Success(listOf(GamingEvent(1, "Show", event, null))))
            assertEquals(listOf("2026-06-15", "2026-06-16"), cards.map { it.startDateIso })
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
