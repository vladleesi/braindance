// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.home

import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.common.GameCardLabel
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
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

/** Releasing this week: the device's date decides which games it shows. */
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

    private fun cardsThisWeek(
        today: LocalDate,
        vararg games: GameItem,
    ) = releasesThisWeek(games.toList(), today)

    @Test
    fun theWeekIsTodayAndTheSixDaysAfterItAndNoOtherDay() {
        val cards =
            cardsThisWeek(
                december10,
                game(1, december10.minus(1, DateTimeUnit.DAY)),
                game(2, december10),
                game(3, december10.plus(6, DateTimeUnit.DAY)),
                game(4, december10.plus(7, DateTimeUnit.DAY)),
                game(5, null),
                game(6, december10.plus(30, DateTimeUnit.DAY)),
            )

        assertEquals(listOf(2, 3), cards.map { it.id })
    }

    @Test
    fun eachGameSaysTodayTomorrowOrItsWeekday() {
        val cards =
            cardsThisWeek(
                december10,
                *(0..6).map { game(it + 1, december10.plus(it, DateTimeUnit.DAY)) }.toTypedArray(),
            )

        assertEquals(
            listOf(
                GameCardLabel.ReleasesToday,
                GameCardLabel.ReleasesTomorrow,
                GameCardLabel.ReleasesOn(DayOfWeek.SATURDAY),
                GameCardLabel.ReleasesOn(DayOfWeek.SUNDAY),
                GameCardLabel.ReleasesOn(DayOfWeek.MONDAY),
                GameCardLabel.ReleasesOn(DayOfWeek.TUESDAY),
                GameCardLabel.ReleasesOn(DayOfWeek.WEDNESDAY),
            ),
            cards.map { it.label },
        )
    }

    @Test
    fun theFirstTenInTheApisOrderAreKeptThenSortedByDayWithTiesInThatOrder() {
        val later = december10.plus(5, DateTimeUnit.DAY)
        // Ten games a later day lead the API's order, so the two for today, ranked after them, are cut.
        val cards =
            cardsThisWeek(
                december10,
                *(1..10).map { game(it, later) }.toTypedArray(),
                game(11, december10),
                game(12, december10),
            )

        assertEquals((1..10).toList(), cards.map { it.id })

        val mixed =
            cardsThisWeek(
                december10,
                game(1, later),
                game(2, december10),
                game(3, later),
                game(4, december10),
            )
        assertEquals(listOf(2, 4, 1, 3), mixed.map { it.id })
    }

    @Test
    fun moreThanTenOnOneDayShowTheTenTheApiRanksFirst() {
        val cards = cardsThisWeek(december10, *(1..14).map { game(it, december10) }.toTypedArray())

        assertEquals((1..10).toList(), cards.map { it.id })
    }

    @Test
    fun aGameWithoutAnIdOrRepeatedIsLeftOutAndAWeekWithoutGamesIsEmpty() {
        val noId = game(1, december10).copy(id = null)
        assertEquals(listOf(2), cardsThisWeek(december10, noId, game(2, december10), game(2, december10)).map { it.id })
        assertEquals(emptyList(), cardsThisWeek(december10))
        assertEquals(emptyList(), cardsThisWeek(december10, game(1, december10.minus(1, DateTimeUnit.DAY))))
    }

    @Test
    fun theShelfIsHiddenOnlyWhenAWeekWithNoGamesHasLoaded() {
        assertTrue(SectionState.Loading.showReleasingThisWeek())
        assertTrue(SectionState.Error(DataError.Network).showReleasingThisWeek(), "a failure stays for Try again")
        assertTrue(SectionState.Success(listOf(GameCardModel(1, "A", ""))).showReleasingThisWeek())
        assertFalse(SectionState.Success(emptyList<GameCardModel>()).showReleasingThisWeek())
    }

    /** The week Home shows at [now] in a zone [hours] from UTC, for a feed of release days around December 11. */
    private suspend fun TestScope.weekAt(
        now: Instant,
        hours: Int,
    ): List<Pair<Int, GameCardLabel?>> {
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
        return assertIs<SectionState.Success<GameCardModel>>(seen.last()).items.map { it.id to it.label }
    }

    @Test
    fun theSameFeedIsADifferentWeekInTheZonesFarthestFromUtc() =
        runTest(dispatcher) {
            // 09:30 UTC on December 11 is 23:30 on the 10th at UTC-10 and 23:30 on the 11th at UTC+14.
            val now = LocalDateTime(2026, 12, 11, 9, 30).toInstant(TimeZone.UTC)

            assertEquals(
                listOf(
                    1 to GameCardLabel.ReleasesToday,
                    2 to GameCardLabel.ReleasesTomorrow,
                    3 to GameCardLabel.ReleasesOn(DayOfWeek.WEDNESDAY),
                ),
                weekAt(now, hours = -10),
                "UTC-10: the 10th through the 16th",
            )
            assertEquals(
                listOf(
                    2 to GameCardLabel.ReleasesToday,
                    3 to GameCardLabel.ReleasesOn(DayOfWeek.WEDNESDAY),
                    4 to GameCardLabel.ReleasesOn(DayOfWeek.THURSDAY),
                ),
                weekAt(now, hours = 14),
                "UTC+14: the 11th through the 17th, and the 18th is a day too far",
            )
        }

    @Test
    fun theCardsFollowTheDeviceDateAcrossMidnightWithoutAnotherRequest() =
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
            assertEquals(listOf(GameCardLabel.ReleasesToday, GameCardLabel.ReleasesTomorrow), seen.last().labels())

            advanceTimeBy(3.minutes)

            assertEquals(1, requests, "midnight asks for nothing")
            // December 10 is over: the game of that day leaves, and the next day's is today's.
            assertEquals(listOf(GameCardLabel.ReleasesToday), seen.last().labels())
            assertEquals(listOf(2), assertIs<SectionState.Success<GameCardModel>>(seen.last()).items.map { it.id })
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
            assertIs<SectionState.Success<GameCardModel>>(seen.last(), "a failed reload keeps the cards")

            // The failure is not remembered as a success: the next return asks again, and its answer replaces them.
            failNext = false
            viewModel.appResumed()
            advanceTimeBy(2.seconds)
            assertEquals(3, requests)
            assertEquals(listOf(3), assertIs<SectionState.Success<GameCardModel>>(seen.last()).items.map { it.id })
        }
}
