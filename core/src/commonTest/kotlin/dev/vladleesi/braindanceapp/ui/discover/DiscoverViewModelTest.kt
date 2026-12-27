// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.discover

import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Discover's two sections load on their own, only when Discover opens, with the rules of Home's shelves. */
class DiscoverViewModelTest : ViewModelTest() {
    private val topPath = "/v1/games/top-of-year"
    private val allTimePath = "/v1/games/all-time"
    private val topJson = """{"year":2026,"games":[{"id":1,"name":"A"}]}"""

    private fun viewModel(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): DiscoverViewModel = DiscoverViewModel(HomeRepo(GamesRemote(mockBackendClient(dispatcher, handler))))

    private fun SectionState<GameCardModel>.titles() =
        assertIs<SectionState.Success<GameCardModel>>(this).items.map { it.title }

    private class Section(
        val path: String,
        val load: (DiscoverViewModel) -> Unit,
        val state: (DiscoverViewModel) -> SectionState<*>,
    )

    private val sections =
        listOf(
            Section(topPath, DiscoverViewModel::loadTopOfYear) { it.topOfYear.value },
            Section(allTimePath, DiscoverViewModel::loadAllTime) { it.allTime.value },
        )

    private fun MockRequestHandleScope.answer(
        path: String,
        name: String,
    ) = respondJson(
        if (path == topPath) """{"year":2026,"games":[{"id":1,"name":"$name"}]}""" else """[{"id":1,"name":"$name"}]""",
    )

    @Test
    fun discoverLoadsEachOfItsTwoRoutesOnceWithoutParametersAndNothingElse() =
        runTest(dispatcher) {
            val requests = mutableListOf<String>()
            val viewModel =
                viewModel { request ->
                    requests += request.url.encodedPath + "?" + request.url.encodedQuery
                    answer(request.url.encodedPath, "A")
                }

            viewModel.load()
            viewModel.load()
            advanceUntilIdle()

            assertEquals(setOf("$topPath?", "$allTimePath?"), requests.toSet())
            assertEquals(2, requests.size, "one request per route: $requests")
            assertEquals(listOf("A"), viewModel.allTime.value.titles())
        }

    @Test
    fun nothingLoadsUntilDiscoverOpens() =
        runTest(dispatcher) {
            var requests = 0
            val viewModel =
                viewModel {
                    requests++
                    respondJson("[]")
                }
            advanceUntilIdle()

            assertEquals(0, requests)
            assertEquals(SectionState.Loading, viewModel.topOfYear.value)
            assertEquals(SectionState.Loading, viewModel.allTime.value)
        }

    @Test
    fun theTopGamesCarryTheirYearOnlyOnceLoaded() =
        runTest(dispatcher) {
            var fail = false
            val viewModel =
                viewModel { request ->
                    when {
                        request.url.encodedPath != topPath -> respondJson("[]")
                        fail -> {
                            delay(1.seconds)
                            respondJson("{}", HttpStatusCode.InternalServerError)
                        }
                        else -> respondJson(topJson)
                    }
                }
            assertNull(viewModel.topOfYear.value.year(), "no year while loading")

            viewModel.load()
            advanceUntilIdle()
            assertEquals(2026, viewModel.topOfYear.value.year())
            assertEquals(
                listOf("A"),
                viewModel.topOfYear.value
                    .cards()
                    .titles(),
            )

            fail = true
            viewModel.loadTopOfYear()
            runCurrent()
            assertNull(viewModel.topOfYear.value.year(), "no year while it loads again")
            assertEquals(SectionState.Loading, viewModel.topOfYear.value.cards())
            advanceUntilIdle()
            assertNull(viewModel.topOfYear.value.year(), "no year after a failure")
            assertIs<SectionState.Error>(viewModel.topOfYear.value.cards())
        }

    @Test
    fun theTopGamesAreAtMostTenWithoutRepeatsInTheOrderTheApiRanksThem() =
        runTest(dispatcher) {
            val games = (1..12).joinToString(",") { """{"id":${if (it == 3) 2 else it},"name":"G$it"}""" }
            val viewModel =
                viewModel { request ->
                    if (request.url.encodedPath == topPath) {
                        respondJson("""{"year":2025,"games":[$games,{"name":"No ID"}]}""")
                    } else {
                        respondJson("[]")
                    }
                }

            viewModel.loadTopOfYear()
            advanceUntilIdle()

            assertEquals(
                listOf("G1", "G2", "G4", "G5", "G6", "G7", "G8", "G9", "G10", "G11"),
                viewModel.topOfYear.value
                    .cards()
                    .titles(),
            )
            assertEquals(2025, viewModel.topOfYear.value.year())
        }

    @Test
    fun anEmptyTopGamesAnswerIsAnEmptyShelfThatKeepsItsYear() =
        runTest(dispatcher) {
            val viewModel = viewModel { respondJson("""{"year":2026,"games":[]}""") }

            viewModel.loadTopOfYear()
            advanceUntilIdle()

            assertEquals(SectionState.Success(emptyList()), viewModel.topOfYear.value.cards())
            assertEquals(2026, viewModel.topOfYear.value.year())
        }

    @Test
    fun cardsWithoutIdsAndRepeatedIdsAreDroppedFromAllTime() =
        runTest(dispatcher) {
            val viewModel = viewModel { respondJson("""[{"name":"No ID"},{"id":3,"name":"C"},{"id":3,"name":"C"}]""") }

            viewModel.loadAllTime()
            advanceUntilIdle()

            assertEquals(listOf("C"), viewModel.allTime.value.titles())
        }

    @Test
    fun aNewerLoadWinsOverASlowerOlderOne() =
        runTest(dispatcher) {
            for (section in sections) {
                var calls = 0
                val viewModel =
                    viewModel { request ->
                        if (request.url.encodedPath != section.path) return@viewModel respondJson("[]")
                        if (++calls == 1) {
                            delay(3.seconds)
                            answer(section.path, "Old")
                        } else {
                            answer(section.path, "New")
                        }
                    }
                section.load(viewModel)
                runCurrent()
                section.load(viewModel)
                advanceUntilIdle()

                assertEquals(2, calls, section.path)
                val state = section.state(viewModel).toString()
                assertTrue("New" in state && "Old" !in state, "${section.path}: $state")
            }
        }

    @Test
    fun refreshLastsUntilBothSectionsHaveFinished() =
        runTest(dispatcher) {
            for (section in sections) {
                val viewModel =
                    viewModel { request ->
                        if (request.url.encodedPath == section.path) delay(2.seconds)
                        if (request.url.encodedPath == topPath) respondJson(topJson) else respondJson("[]")
                    }

                viewModel.refresh()
                runCurrent()
                advanceTimeBy(1.seconds)
                assertTrue(viewModel.isRefreshing.value, "${section.path} is still loading")

                advanceUntilIdle()
                assertFalse(viewModel.isRefreshing.value, section.path)
            }
        }

    @Test
    fun aFailedSectionLeavesTheOtherAndReloadsOnReturnOnce() =
        runTest(dispatcher) {
            for (section in sections) {
                val calls = mutableMapOf<String, Int>()
                var works = false
                val viewModel =
                    viewModel { request ->
                        val path = request.url.encodedPath
                        calls[path] = (calls[path] ?: 0) + 1
                        when {
                            path == section.path && !works -> respondJson("{}", HttpStatusCode.InternalServerError)
                            path == topPath -> respondJson(topJson)
                            else -> respondJson("[]")
                        }
                    }
                viewModel.load()
                advanceUntilIdle()
                assertIs<SectionState.Error>(section.state(viewModel), section.path)
                val before = calls.toMap()
                works = true

                viewModel.reloadFailedSections()
                advanceUntilIdle()
                viewModel.reloadFailedSections()
                advanceUntilIdle()

                assertIs<SectionState.Success<*>>(section.state(viewModel), section.path)
                assertEquals(before.getValue(section.path) + 1, calls[section.path], section.path)
                (before.keys - section.path).forEach { assertEquals(before[it], calls[it], "$it was loaded") }
            }
        }

    @Test
    fun aLoadThatFailedAfterTheAppCameBackIsAskedAgainOnce() =
        runTest(dispatcher) {
            for (section in sections) {
                var calls = 0
                val viewModel =
                    viewModel { request ->
                        if (request.url.encodedPath != section.path) return@viewModel respondJson("[]")
                        val call = ++calls
                        delay(3.seconds)
                        if (call == 1) respondJson("{}", HttpStatusCode.BadRequest) else answer(section.path, "A")
                    }
                viewModel.load()
                runCurrent()
                viewModel.appStopped()
                advanceTimeBy(1.seconds)
                viewModel.appResumed()
                advanceUntilIdle()

                assertEquals(2, calls, "${section.path}: one first load and one more")
                assertIs<SectionState.Success<*>>(section.state(viewModel), section.path)
            }
        }
}
