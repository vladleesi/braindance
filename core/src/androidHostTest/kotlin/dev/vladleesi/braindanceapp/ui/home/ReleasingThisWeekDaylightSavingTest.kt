// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.home

import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.ui.common.GameCardLabel
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The week follows the device's date on the day the clocks go forward, which has 23 hours. It runs on the JVM, which
 * knows named time zones. Kotlin/JS, which has none without extra data, reads the browser's own offsets instead, so
 * this checks the date arithmetic that every target shares.
 */
class ReleasingThisWeekDaylightSavingTest {
    private val zone = TimeZone.of("America/New_York")

    private fun game(
        id: Int,
        releaseDay: LocalDate,
    ) = GameItem(
        cover = null,
        firstReleaseDate = releaseDay.atStartOfDayIn(TimeZone.UTC).epochSeconds,
        genres = null,
        id = id,
        name = "G$id",
        platforms = null,
        releaseDates = null,
        screenshots = null,
        websites = null,
        summary = null,
        storyline = null,
        videos = null,
    )

    private fun TestScope.clockFrom(start: Instant) =
        object : Clock {
            override fun now(): Instant = start + testScheduler.currentTime.milliseconds
        }

    @Test
    fun theDayWithTwentyThreeHoursIsOneDayInTheWeek() =
        runTest(StandardTestDispatcher()) {
            // 23:30 on March 7, 2026, the evening before the clocks go forward in New York.
            val start = LocalDateTime(2026, 3, 7, 23, 30).toInstant(zone)
            val clock = clockFrom(start)
            val feed =
                MutableStateFlow<SectionState<GameItem>>(
                    SectionState.Success(listOf(game(1, LocalDate(2026, 3, 8)), game(2, LocalDate(2026, 3, 9)))),
                )
            val seen = mutableListOf<List<GameCardLabel?>>()
            backgroundScope.launch {
                releaseCards(feed, clock) { zone }.collect { state ->
                    seen += assertIs<SectionState.Success<GameCardModel>>(state).items.map { it.label }
                }
            }
            advanceTimeBy(1.minutes)
            assertEquals(
                listOf(GameCardLabel.ReleasesTomorrow, GameCardLabel.ReleasesOn(DayOfWeek.MONDAY)),
                seen.last(),
            )

            // 00:05 on March 8.
            advanceTimeBy(35.minutes)
            assertEquals(listOf(GameCardLabel.ReleasesToday, GameCardLabel.ReleasesTomorrow), seen.last())

            // 23:30 on March 8 is 23 hours of wall time later, and it is still that day.
            advanceTimeBy(22.hours + 25.minutes)
            assertEquals(LocalDate(2026, 3, 8), clock.now().toLocalDateTime(zone).date)
            assertEquals(listOf(GameCardLabel.ReleasesToday, GameCardLabel.ReleasesTomorrow), seen.last())

            // 00:30 on March 9.
            advanceTimeBy(1.hours)
            assertEquals(listOf(GameCardLabel.ReleasesToday), seen.last())
        }
}
