// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Releasing this week: the device's date decides which days it shows, and each day which games. */
class ReleasingThisWeekTest : HomeViewModelTestBase() {
    private val december10 = LocalDate(2026, 12, 10)

    private fun game(
        id: Int,
        releaseDay: LocalDate?,
    ) = GameItem(
        cover = null,
        firstReleaseDate = releaseDay?.atStartOfDayIn(TimeZone.UTC)?.epochSeconds,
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

    private fun daysThisWeek(
        today: LocalDate,
        vararg games: GameItem,
    ) = releaseDaysOf(games.toList(), today)

    /** Each day as how far it is from today and the IDs of the games it shows. */
    private fun List<ReleaseDay>.shape() = map { day -> day.daysFromToday to day.games.map { it.id } }

    @Test
    fun theWeekIsTodayAndTheSixDaysAfterItAndNoOtherDay() {
        val days =
            daysThisWeek(
                december10,
                game(1, december10.minus(1, DateTimeUnit.DAY)),
                game(2, december10),
                game(3, december10.plus(6, DateTimeUnit.DAY)),
                game(4, december10.plus(7, DateTimeUnit.DAY)),
                game(5, null),
                game(6, december10.plus(30, DateTimeUnit.DAY)),
            )

        assertEquals(listOf(0 to listOf(2), 6 to listOf(3)), days.shape())
    }

    @Test
    fun eachDayKnowsItsDateHowFarItIsAndItsWeekAndCardsCarryNoLabel() {
        val days = daysThisWeek(december10, game(1, december10), game(2, december10.plus(3, DateTimeUnit.DAY)))

        assertEquals(listOf(december10, LocalDate(2026, 12, 13)), days.map { it.date })
        assertEquals(listOf(0, 3), days.map { it.daysFromToday })
        assertTrue(days.all { it.weekStart == december10 && it.weekEnd == LocalDate(2026, 12, 16) })
        assertTrue(days.flatMap { it.games }.all { it.label == null }, "the day says when a game comes out")
    }

    @Test
    fun daysRunFromTodayAndDaysWithoutGamesAreLeftOut() {
        val later = december10.plus(5, DateTimeUnit.DAY)
        // The API ranks a later day's game first. The days still run in date order, and each keeps the API's order.
        val days =
            daysThisWeek(
                december10,
                game(1, later),
                game(2, december10),
                game(3, later),
                game(4, december10),
            )

        assertEquals(listOf(0 to listOf(2, 4), 5 to listOf(1, 3)), days.shape())
    }

    @Test
    fun aDayShowsItsFirstFourAndCountsTheRest() {
        val days =
            daysThisWeek(
                december10,
                *(1..10).map { game(it, december10) }.toTypedArray(),
                game(11, december10.plus(1, DateTimeUnit.DAY)),
            )

        assertEquals(listOf(0 to listOf(1, 2, 3, 4), 1 to listOf(11)), days.shape())
        assertEquals(listOf(6, 0), days.map { it.more })
        assertEquals(listOf(10, 1), days.map { it.gameCount })
    }

    @Test
    fun aGameWithoutAnIdOrRepeatedIsLeftOutAndAWeekWithoutGamesIsEmpty() {
        val noId = game(1, december10).copy(id = null)
        assertEquals(
            listOf(0 to listOf(2)),
            daysThisWeek(december10, noId, game(2, december10), game(2, december10)).shape(),
        )
        assertEquals(emptyList(), daysThisWeek(december10))
        assertEquals(emptyList(), daysThisWeek(december10, game(1, december10.minus(1, DateTimeUnit.DAY))))
    }

    @Test
    fun theShelfIsHiddenOnlyWhenAWeekWithNoGamesHasLoaded() {
        val day = ReleaseDay(december10, 0, listOf(GameCardModel(1, "A", "")), more = 0)
        assertTrue(SectionState.Loading.showReleasingThisWeek())
        assertTrue(SectionState.Error(DataError.Network).showReleasingThisWeek(), "a failure stays for Try again")
        assertTrue(SectionState.Success(listOf(day)).showReleasingThisWeek())
        assertFalse(SectionState.Success(emptyList<ReleaseDay>()).showReleasingThisWeek())
    }

    /** The week Home shows at [now] in a zone [hours] from UTC, for a feed of release days around December 11. */
    private suspend fun TestScope.weekAt(
        now: Instant,
        hours: Int,
    ): List<Pair<Int, List<Int>>> {
        val feed =
            weekFeedJson(
                1 to LocalDate(2026, 12, 10),
                2 to LocalDate(2026, 12, 11),
                3 to LocalDate(2026, 12, 16),
                4 to LocalDate(2026, 12, 17),
                5 to LocalDate(2026, 12, 18),
            )
        val zone = UtcOffset(hours = hours).asTimeZone()
        val viewModel =
            rawViewModel(clock = clockFrom(now), zone = { zone }) { request ->
                if (request.url.encodedPath == "/v1/games/this-week") respondJson(feed) else respondJson("[]")
            }
        val seen = collectWeek(viewModel)
        viewModel.loadReleasingThisWeek()
        advanceTimeBy(1.seconds)
        return seen.last().days()
    }

    @Test
    fun theSameFeedIsADifferentWeekInTheZonesFarthestFromUtc() =
        runTest(dispatcher) {
            // 09:30 UTC on December 11 is 23:30 on the 10th at UTC-10 and 23:30 on the 11th at UTC+14.
            val now = LocalDateTime(2026, 12, 11, 9, 30).toInstant(TimeZone.UTC)

            assertEquals(
                listOf(0 to listOf(1), 1 to listOf(2), 6 to listOf(3)),
                weekAt(now, hours = -10),
                "UTC-10: the 10th through the 16th",
            )
            assertEquals(
                listOf(0 to listOf(2), 5 to listOf(3), 6 to listOf(4)),
                weekAt(now, hours = 14),
                "UTC+14: the 11th through the 17th, and the 18th is a day too far",
            )
        }

    @Test
    fun theDaysFollowTheDeviceDateAcrossMidnightWithoutAnotherRequest() =
        runTest(dispatcher) {
            val zone = UtcOffset(hours = 2).asTimeZone()
            // 23:58 on December 10 in the device's zone.
            val start = LocalDateTime(2026, 12, 10, 23, 58).toInstant(zone)
            var requests = 0
            val viewModel =
                rawViewModel(clock = clockFrom(start), zone = { zone }) { request ->
                    if (request.url.encodedPath == "/v1/games/this-week") {
                        requests++
                        respondJson(weekFeedJson(1 to LocalDate(2026, 12, 10), 2 to LocalDate(2026, 12, 11)))
                    } else {
                        respondJson("[]")
                    }
                }
            val seen = collectWeek(viewModel)

            viewModel.loadReleasingThisWeek()
            advanceTimeBy(1.seconds)
            assertEquals(listOf(0 to listOf(1), 1 to listOf(2)), seen.last().days())

            advanceTimeBy(3.minutes)

            assertEquals(1, requests, "midnight asks for nothing")
            // December 10 is over: the game of that day leaves, and the next day's is today's.
            assertEquals(listOf(0 to listOf(2)), seen.last().days())
        }

    @Test
    fun returningOnALaterDateLoadsTheWeekAgainBehindTheCardsOnScreen() =
        runTest(dispatcher) {
            // Ten hours ahead of UTC, so the device's date and the UTC date differ for part of every day.
            val zone = UtcOffset(hours = 10).asTimeZone()
            val start = LocalDateTime(2026, 12, 10, 20, 0).toInstant(zone)
            var requests = 0
            var failNext = false
            val viewModel =
                rawViewModel(clock = clockFrom(start), zone = { zone }) { request ->
                    if (request.url.encodedPath != "/v1/games/this-week") return@rawViewModel respondJson("[]")
                    requests++
                    delay(1.seconds)
                    if (failNext) {
                        respondJson("{}", HttpStatusCode.InternalServerError)
                    } else {
                        respondJson(weekFeedJson(requests to LocalDate(2026, 12, 10 + requests)))
                    }
                }
            val seen = collectWeek(viewModel)
            viewModel.loadReleasingThisWeek()
            advanceTimeBy(2.seconds)
            assertEquals(1, requests)

            // Back on the same date: nothing is asked.
            viewModel.appStopped()
            advanceTimeBy(1.hours)
            viewModel.appResumed()
            advanceTimeBy(2.seconds)
            assertEquals(1, requests, "the date has not changed")

            // Back on a later date: asked again, with the cards kept until the answer arrives.
            advanceTimeBy(5.hours)
            val shown = seen.size
            failNext = true
            viewModel.appStopped()
            viewModel.appResumed()
            viewModel.appResumed()
            advanceTimeBy(500.milliseconds)
            assertEquals(2, requests, "one load, not one per return")
            assertTrue(seen.drop(shown).none { it == SectionState.Loading }, "the cards stay: ${seen.drop(shown)}")
            advanceTimeBy(2.seconds)
            assertIs<SectionState.Success<ReleaseDay>>(seen.last(), "a failed reload keeps the cards")

            // The failure is not remembered as a success: the next return asks again, and its answer replaces them.
            failNext = false
            viewModel.appResumed()
            advanceTimeBy(2.seconds)
            assertEquals(3, requests)
            assertEquals(listOf(3), seen.last().days().flatMap { (_, ids) -> ids })
        }
}
