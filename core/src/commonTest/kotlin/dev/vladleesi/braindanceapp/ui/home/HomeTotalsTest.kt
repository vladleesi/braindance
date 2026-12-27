// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.common.SectionState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

/**
 * The totals the web's Home banner counts come from the whole lists, not from what the shelves show (owner
 * 2026-12-21: "redesing main banner on home, follow my design!").
 */
class HomeTotalsTest : HomeViewModelTestBase() {
    private val today = LocalDate(2026, 12, 21)

    @Test
    fun theGiveawayTotalIsTheWholeListWhileTheShelfShowsItsFirstPage() =
        runTest(dispatcher) {
            val giveaways = (1..25).joinToString(",", "[", "]") { """{"id":$it,"title":"Free $it"}""" }
            val viewModel =
                viewModel { request ->
                    respondJson(if (request.url.encodedPath == "/v1/giveaways") giveaways else "[]")
                }

            viewModel.load()
            advanceUntilIdle()

            assertEquals(25, viewModel.giveawayTotal.value)
            assertEquals(20, assertIs<SectionState.Success<*>>(viewModel.giveaways.value).items.size)
        }

    @Test
    fun theReleaseTotalCountsEveryGameThisWeekAsTheDaysDo() =
        runTest(dispatcher) {
            // Twelve games over this week, and one the day after it ends.
            val week = (0 until 12).map { it + 1 to today.plus(it % 7, DateTimeUnit.DAY) }
            val feed = weekFeedJson(*(week + (99 to today.plus(7, DateTimeUnit.DAY))).toTypedArray())
            val viewModel =
                rawViewModel(clock = clockFrom(midnightUtc(today)), zone = { TimeZone.UTC }) { request ->
                    respondJson(if (request.url.encodedPath == "/v1/games/this-week") feed else "[]")
                }
            watch(viewModel)

            viewModel.loadReleasingThisWeek()

            assertEquals(12, viewModel.releaseTotal.first { it != null })
            val days = assertIs<SectionState.Success<ReleaseDay>>(viewModel.releasingThisWeek.value).items
            assertEquals(12, days.sumOf { it.gameCount })
            assertEquals(7, days.size)
        }

    @Test
    fun aFailedWeekHasNoTotal() =
        runTest(dispatcher) {
            val viewModel =
                rawViewModel(clock = clockFrom(midnightUtc(today)), zone = { TimeZone.UTC }) {
                    respondJson("{}", HttpStatusCode.InternalServerError)
                }
            val totals = mutableListOf<Int?>()
            watch(viewModel)
            backgroundScope.launch { viewModel.releaseTotal.collect { totals += it } }

            viewModel.loadReleasingThisWeek()
            advanceTimeBy(10.seconds)

            assertIs<SectionState.Error>(viewModel.releasingThisWeek.value)
            assertEquals(listOf<Int?>(null), totals.distinct())
        }
}
