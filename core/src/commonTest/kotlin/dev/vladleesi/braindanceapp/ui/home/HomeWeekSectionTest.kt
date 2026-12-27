// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.common.SectionState
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Releasing this week keeps every guarantee of the sections it joined: independence, return rules, and refresh. */
class HomeWeekSectionTest : HomeViewModelTestBase() {
    private val weekPath = "/v1/games/this-week"

    private val noon = LocalDateTime(2026, 12, 10, 12, 0).toInstant(TimeZone.UTC)

    /**
     * An answer with one game named [name]. It releases on December 10, which is today at [noon] in UTC.
     */
    private fun MockRequestHandleScope.answer(name: String) =
        respondJson("""[{"id":1,"name":"$name","first_release_date":1796860800}]""")

    @Test
    fun homeLoadsItsFiveRoutesOnceAndNeverTheDiscoverOnes() =
        runTest(dispatcher) {
            val paths = mutableListOf<String>()
            val viewModel =
                rawViewModel { request ->
                    paths += request.url.encodedPath
                    respondJson(if (request.url.encodedPath == "/v1/events") "[]" else """[{"id":1,"name":"A"}]""")
                }

            viewModel.load()
            advanceUntilIdle()

            assertEquals(
                setOf(
                    "/v1/games/trending",
                    "/v1/games/this-week",
                    "/v1/games/anticipated",
                    "/v1/giveaways",
                    "/v1/events",
                ),
                paths.toSet(),
            )
            assertEquals(paths.size, paths.toSet().size, "one request per route: $paths")
        }

    @Test
    fun aNewerLoadOfTheWeekWinsOverASlowerOlderOne() =
        runTest(dispatcher) {
            var calls = 0
            val viewModel =
                rawViewModel(clock = clockFrom(noon), zone = { TimeZone.UTC }) { request ->
                    if (request.url.encodedPath != weekPath) return@rawViewModel respondJson("[]")
                    if (++calls == 1) {
                        delay(3.seconds)
                        answer("Old")
                    } else {
                        answer("New")
                    }
                }
            watch(viewModel)
            viewModel.loadReleasingThisWeek()
            runCurrent()
            viewModel.loadReleasingThisWeek()
            advanceTimeBy(10.seconds)

            assertEquals(2, calls, weekPath)
            assertTrue(
                "New" in viewModel.releasingThisWeek.value.toString(),
                "$weekPath: ${viewModel.releasingThisWeek.value}",
            )
            assertTrue("Old" !in viewModel.releasingThisWeek.value.toString(), weekPath)
        }

    @Test
    fun refreshLastsUntilTheWeekHasFinished() =
        runTest(dispatcher) {
            val viewModel =
                rawViewModel { request ->
                    if (request.url.encodedPath == weekPath) delay(2.seconds)
                    when (request.url.encodedPath) {
                        else -> respondJson("[]")
                    }
                }

            viewModel.refresh()
            runCurrent()
            advanceTimeBy(1.seconds)
            assertTrue(viewModel.isRefreshing.value, "$weekPath is still loading")

            advanceUntilIdle()
            assertFalse(viewModel.isRefreshing.value, weekPath)
        }

    @Test
    fun aFailedWeekDoesNotAffectTheOtherSections() =
        runTest(dispatcher) {
            val viewModel =
                rawViewModel { request ->
                    if (request.url.encodedPath == weekPath) {
                        respondJson("{}", HttpStatusCode.InternalServerError)
                    } else {
                        respondJson("[]")
                    }
                }

            watch(viewModel)
            viewModel.load()
            advanceTimeBy(10.seconds)

            assertIs<SectionState.Error>(viewModel.releasingThisWeek.value, weekPath)
            assertIs<SectionState.Success<*>>(viewModel.trendingNow.value, weekPath)
            assertIs<SectionState.Success<*>>(viewModel.mostAnticipated.value, weekPath)
            assertIs<SectionState.Success<*>>(viewModel.giveaways.value, weekPath)
        }

    @Test
    fun comingBackReloadsTheWeekOnlyWhenItFailed() =
        runTest(dispatcher) {
            val calls = mutableMapOf<String, Int>()
            var works = false
            val viewModel =
                rawViewModel { request ->
                    val path = request.url.encodedPath
                    calls[path] = (calls[path] ?: 0) + 1
                    if (path == weekPath &&
                        !works
                    ) {
                        respondJson("{}", HttpStatusCode.InternalServerError)
                    } else {
                        respondJson("[]")
                    }
                }
            watch(viewModel)
            viewModel.load()
            advanceTimeBy(10.seconds)
            val before = calls.toMap()
            works = true

            viewModel.reloadFailedSections()
            advanceTimeBy(10.seconds)
            viewModel.reloadFailedSections()
            advanceTimeBy(10.seconds)

            assertIs<SectionState.Success<*>>(viewModel.releasingThisWeek.value, weekPath)
            assertEquals(before.getValue(weekPath) + 1, calls[weekPath], weekPath)
            (before.keys - weekPath).forEach { assertEquals(before[it], calls[it], "$it was loaded") }
        }

    @Test
    fun aWeekThatFailedAfterTheAppCameBackIsAskedAgainOnce() =
        runTest(dispatcher) {
            var calls = 0
            val viewModel =
                rawViewModel(clock = clockFrom(noon), zone = { TimeZone.UTC }) { request ->
                    if (request.url.encodedPath != weekPath) return@rawViewModel respondJson("[]")
                    val call = ++calls
                    delay(3.seconds)
                    if (call == 1) respondJson("{}", HttpStatusCode.BadRequest) else answer("A")
                }
            watch(viewModel)
            viewModel.load()
            runCurrent()
            viewModel.appStopped()
            advanceTimeBy(1.seconds)
            viewModel.appResumed()
            advanceTimeBy(10.seconds)

            assertEquals(2, calls, "$weekPath: one first load and one more")
            assertIs<SectionState.Success<*>>(viewModel.releasingThisWeek.value, weekPath)
        }
}
