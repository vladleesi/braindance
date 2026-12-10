// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.api.remote.GamerPowerRemote
import dev.vladleesi.braindanceapp.data.api.remote.GamesRemote
import dev.vladleesi.braindanceapp.data.repository.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.repository.HomeRepo
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.components.giveaways.GiveawayItemModel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class HomeViewModelTest : ViewModelTest() {
    private fun viewModel(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): HomeViewModel {
        val client = mockBackendClient(dispatcher, handler)
        return HomeViewModel(HomeRepo(GamesRemote(client)), GamerPowerRepo(GamerPowerRemote(client)))
    }

    private fun SectionState<GameCardModel>.cardTitles() =
        assertIs<SectionState.Success<GameCardModel>>(this).items.map { it.title }

    @Test
    fun loadFillsEverySection() =
        runTest(dispatcher) {
            val viewModel =
                viewModel { request ->
                    when (request.url.encodedPath) {
                        "/v1/events" -> respondJson("""[{"id":7,"name":"Show","start_time":42}]""")
                        "/v1/giveaways" -> respondJson("""[{"id":9,"title":"Free"}]""")
                        else -> respondJson("""[{"id":1,"name":"A"}]""")
                    }
                }

            viewModel.load()
            advanceUntilIdle()

            assertEquals(
                "Show",
                (viewModel.events.first { it is SectionState.Success } as SectionState.Success).items.single().name,
            )
            assertEquals(listOf("A"), viewModel.trendingNow.value.cardTitles())
            assertIs<SectionState.Success<*>>(viewModel.giveaways.value)
            assertEquals(listOf("A"), viewModel.mostAnticipated.value.cardTitles())
        }

    @Test
    fun failedSectionShowsErrorWithoutAffectingOthers() =
        runTest(dispatcher) {
            val viewModel =
                viewModel { request ->
                    if (request.url.encodedPath == "/v1/games/trending") {
                        respondJson("{}", HttpStatusCode.InternalServerError)
                    } else {
                        respondJson("[]")
                    }
                }

            viewModel.load()
            advanceUntilIdle()

            assertIs<SectionState.Error>(viewModel.trendingNow.value)
            assertIs<SectionState.Success<*>>(viewModel.mostAnticipated.value)
        }

    @Test
    fun cancellationIsNotReportedAsAnError() =
        runTest(dispatcher) {
            val viewModel =
                viewModel {
                    delay(1.seconds)
                    respondJson("[]")
                }

            viewModel.load()
            runCurrent()
            viewModel.viewModelScope.cancel()
            advanceUntilIdle()

            assertEquals(SectionState.Loading, viewModel.trendingNow.value)
            assertEquals(SectionState.Loading, viewModel.mostAnticipated.value)
            assertEquals(SectionState.Loading, viewModel.giveaways.value)
        }

    @Test
    fun aSecondRefreshWinsOverASlowerFirstLoad() =
        runTest(dispatcher) {
            var trendingCalls = 0
            val viewModel =
                viewModel { request ->
                    if (request.url.encodedPath != "/v1/games/trending") return@viewModel respondJson("[]")
                    trendingCalls++
                    if (trendingCalls == 1) {
                        delay(3.seconds)
                        respondJson("""[{"id":1,"name":"Old"}]""")
                    } else {
                        respondJson("""[{"id":2,"name":"New"}]""")
                    }
                }

            viewModel.load()
            runCurrent()
            viewModel.refresh()
            advanceUntilIdle()

            assertEquals(listOf("New"), viewModel.trendingNow.value.cardTitles())
            assertEquals(2, trendingCalls)
        }

    @Test
    fun refreshingLastsUntilEverySectionFinishes() =
        runTest(dispatcher) {
            val viewModel =
                viewModel { request ->
                    if (request.url.encodedPath == "/v1/games/anticipated") delay(2.seconds)
                    respondJson("[]")
                }

            viewModel.refresh()
            runCurrent()
            assertTrue(viewModel.isRefreshing.value)

            advanceTimeBy(1.seconds)
            assertTrue(viewModel.isRefreshing.value, "anticipated games are still loading")

            advanceUntilIdle()
            assertFalse(viewModel.isRefreshing.value)
        }

    @Test
    fun comingBackReloadsOnlyTheSectionsThatFailed() =
        runTest(dispatcher) {
            val calls = mutableMapOf<String, Int>()
            var trendingWorks = false
            val viewModel =
                viewModel { request ->
                    val path = request.url.encodedPath
                    calls[path] = (calls[path] ?: 0) + 1
                    when {
                        path == "/v1/games/trending" && !trendingWorks ->
                            respondJson("{}", HttpStatusCode.InternalServerError)
                        path == "/v1/events" -> respondJson("""[{"id":7,"name":"Show","start_time":42}]""")
                        else -> respondJson("""[{"id":1,"name":"A"}]""")
                    }
                }
            viewModel.load()
            advanceUntilIdle()
            assertIs<SectionState.Error>(viewModel.trendingNow.value)
            val before = calls.toMap()
            trendingWorks = true

            viewModel.reloadFailedSections()
            advanceUntilIdle()

            assertEquals(listOf("A"), viewModel.trendingNow.value.cardTitles())
            assertTrue(calls.getValue("/v1/games/trending") > before.getValue("/v1/games/trending"))
            val loaded = calls.keys - "/v1/games/trending"
            assertTrue(loaded.isNotEmpty())
            loaded.forEach { path -> assertEquals(before[path], calls[path], "$path is a loaded section: $calls") }
        }

    @Test
    fun rapidReturnsKeepOneLoadPerFailedSection() =
        runTest(dispatcher) {
            var trendingCalls = 0
            var trendingWorks = false
            val viewModel =
                viewModel { request ->
                    if (request.url.encodedPath != "/v1/games/trending") return@viewModel respondJson("[]")
                    trendingCalls++
                    if (trendingWorks) {
                        delay(2.seconds)
                        respondJson("""[{"id":1,"name":"A"}]""")
                    } else {
                        respondJson("{}", HttpStatusCode.InternalServerError)
                    }
                }
            viewModel.load()
            advanceUntilIdle()
            val failedCalls = trendingCalls
            trendingWorks = true

            viewModel.reloadFailedSections()
            runCurrent()
            assertEquals(SectionState.Loading, viewModel.trendingNow.value)
            viewModel.reloadFailedSections()
            viewModel.reloadFailedSections()
            advanceUntilIdle()

            assertEquals(failedCalls + 1, trendingCalls, "returning again while it loads starts nothing new")
            assertEquals(listOf("A"), viewModel.trendingNow.value.cardTitles())
        }

    @Test
    fun comingBackWhileEverythingIsLoadingOrLoadedReadsNothing() =
        runTest(dispatcher) {
            var calls = 0
            val viewModel =
                viewModel {
                    calls++
                    delay(2.seconds)
                    respondJson("[]")
                }
            viewModel.load()
            runCurrent()
            val started = calls

            viewModel.reloadFailedSections()
            advanceUntilIdle()
            val afterLoad = calls
            viewModel.reloadFailedSections()
            advanceUntilIdle()

            assertEquals(started, afterLoad, "sections that were loading are not started again")
            assertEquals(afterLoad, calls, "sections that loaded are not read again")
        }

    @Test
    fun aLoadThatWasRunningWhenTheAppLeftAndFailsAfterItCameBackIsAskedAgainOnce() =
        runTest(dispatcher) {
            var trendingCalls = 0
            val viewModel =
                viewModel { request ->
                    if (request.url.encodedPath != "/v1/games/trending") return@viewModel respondJson("[]")
                    val call = ++trendingCalls
                    delay(3.seconds)
                    if (call == 1) {
                        respondJson("{}", HttpStatusCode.BadRequest)
                    } else {
                        respondJson("""[{"id":1,"name":"A"}]""")
                    }
                }
            viewModel.load()
            runCurrent()
            assertEquals(SectionState.Loading, viewModel.trendingNow.value)
            viewModel.appStopped()
            advanceTimeBy(1.seconds)
            viewModel.appResumed()
            runCurrent()
            assertEquals(SectionState.Loading, viewModel.trendingNow.value, "returning does not start a second load")
            advanceUntilIdle()

            assertEquals(listOf("A"), viewModel.trendingNow.value.cardTitles(), "the failed load was asked again")
            assertEquals(2, trendingCalls, "one first load and one more")
        }

    @Test
    fun aSecondFailureAfterTheExtraAskStaysAnErrorWithoutLooping() =
        runTest(dispatcher) {
            var trendingCalls = 0
            val viewModel =
                viewModel { request ->
                    if (request.url.encodedPath != "/v1/games/trending") return@viewModel respondJson("[]")
                    trendingCalls++
                    delay(2.seconds)
                    respondJson("{}", HttpStatusCode.BadRequest)
                }
            viewModel.load()
            runCurrent()
            viewModel.appStopped()
            viewModel.appResumed()
            advanceUntilIdle()

            assertIs<SectionState.Error>(viewModel.trendingNow.value)
            assertEquals(2, trendingCalls)
        }

    @Test
    fun aLoadThatFailsWhileTheAppIsStillAwayIsReloadedOnReturnNotBefore() =
        runTest(dispatcher) {
            var trendingCalls = 0
            val viewModel =
                viewModel { request ->
                    if (request.url.encodedPath != "/v1/games/trending") return@viewModel respondJson("[]")
                    trendingCalls++
                    delay(2.seconds)
                    respondJson("{}", HttpStatusCode.BadRequest)
                }
            viewModel.load()
            runCurrent()
            viewModel.appStopped()
            advanceUntilIdle()
            assertEquals(1, trendingCalls, "nothing is asked again while the app is away")
            assertIs<SectionState.Error>(viewModel.trendingNow.value)

            viewModel.appResumed()
            advanceUntilIdle()

            assertEquals(2, trendingCalls)
        }

    @Test
    fun aFailedSectionStillRetriesByHand() =
        runTest(dispatcher) {
            var trendingWorks = false
            val viewModel =
                viewModel { request ->
                    if (request.url.encodedPath == "/v1/games/trending" && !trendingWorks) {
                        respondJson("{}", HttpStatusCode.InternalServerError)
                    } else {
                        respondJson("""[{"id":1,"name":"A"}]""")
                    }
                }
            viewModel.load()
            advanceUntilIdle()
            viewModel.reloadFailedSections()
            advanceUntilIdle()
            assertIs<SectionState.Error>(viewModel.trendingNow.value)
            trendingWorks = true

            viewModel.loadTrendingNow()
            advanceUntilIdle()

            assertEquals(listOf("A"), viewModel.trendingNow.value.cardTitles())
        }

    @Test
    fun cardsWithoutIdsAndDuplicateIdsAreDropped() =
        runTest(dispatcher) {
            val viewModel =
                viewModel { request ->
                    when (request.url.encodedPath) {
                        "/v1/games/trending" -> respondJson("""[{"id":1,"name":"A"},{"id":1,"name":"A"},{"id":2}]""")
                        "/v1/games/anticipated" -> respondJson("""[{"name":"No ID"},{"id":3},{"id":3},{"id":4}]""")
                        else -> respondJson("""[{"title":"No ID"},{"id":9},{"id":9},{"id":10}]""")
                    }
                }

            viewModel.load()
            advanceUntilIdle()

            fun SectionState<*>.ids() =
                assertIs<SectionState.Success<*>>(this).items.map {
                    when (it) {
                        is GameCardModel -> it.id
                        is GiveawayItemModel -> it.id
                        else -> error("unexpected $it")
                    }
                }
            assertEquals(listOf(1, 2), viewModel.trendingNow.value.ids())
            assertEquals(listOf(3, 4), viewModel.mostAnticipated.value.ids())
            assertEquals(listOf(9, 10), viewModel.giveaways.value.ids())
        }
}
