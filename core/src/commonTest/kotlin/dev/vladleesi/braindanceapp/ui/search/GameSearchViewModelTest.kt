// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.search

import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.analytics.failingAnalytics
import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.api.MAX_RETRIES
import dev.vladleesi.braindanceapp.data.api.REQUEST_TIMEOUT
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.common.GameCardLabel
import dev.vladleesi.braindanceapp.ui.common.MoreResults
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class GameSearchViewModelTest : ViewModelTest() {
    /** The search requests the mock backend received, as `query:page`. */
    private val requests = mutableListOf<String>()

    /** What the view model reported to visit counting. */
    private val analytics = RecordingAnalytics()

    private fun searched(results: String) = "search" to mapOf("results" to results)

    private fun viewModel(
        handler: suspend MockRequestHandleScope.(query: String, page: Int) -> HttpResponseData =
            { query, page -> respondJson(page(query, page, count = 20)) },
    ): GameSearchViewModel {
        val client =
            mockBackendClient(dispatcher) { request: HttpRequestData ->
                assertEquals("/v1/games/search", request.url.encodedPath)
                // A fixed parameter order keeps one edge-cache URL per page.
                val names =
                    request.url.encodedQuery
                        .split('&')
                        .map { it.substringBefore('=') }
                assertEquals(listOf("q", "page", "pageSize"), names)
                val parameters = request.url.parameters
                assertEquals("20", parameters["pageSize"])
                val query = checkNotNull(parameters["q"])
                val page = checkNotNull(parameters["page"]).toInt()
                requests += "$query:$page"
                this.handler(query, page)
            }
        return GameSearchViewModel(
            GameSearchRepo(GamesRemote(client)),
            dispatcher.scheduler.timeSource,
            analytics,
        )
    }

    /** A card whose ID encodes the query's length, the page, and its index, so pages never share an ID by accident. */
    private fun card(
        query: String,
        page: Int,
        index: Int,
    ): String {
        val id = query.length * 100_000 + page * 1_000 + index
        return """{"id":$id,"name":"$query $page.$index","first_release_date":1500000000}"""
    }

    private fun page(
        query: String,
        page: Int,
        count: Int,
    ): String = (0 until count).joinToString(",", "[", "]") { index -> card(query, page, index) }

    private fun SearchState.titles(): List<String> = assertIs<SearchState.Results>(this).games.map { it.title }

    private fun TestScope.typeAndWait(
        viewModel: GameSearchViewModel,
        text: String,
    ) {
        viewModel.onQueryChange(text)
        advanceUntilIdle()
    }

    @Test
    fun typingWaitsForAPauseAndSearchesOnlyTheLastText() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            for (text in listOf("ze", "zel", "zeld", "zelda")) {
                viewModel.onQueryChange(text)
                advanceTimeBy(GameSearchViewModel.DEBOUNCE / 2)
            }
            assertEquals(SearchState.Loading("zelda"), viewModel.state.value)
            assertEquals(emptyList(), requests, "no request while typing")

            advanceUntilIdle()
            assertEquals(listOf("zelda:1"), requests)
            assertEquals(
                20,
                viewModel.state.value
                    .titles()
                    .size,
            )
        }

    @Test
    fun textThatNormalizesToTheSameQuerySendsNothing() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            typeAndWait(viewModel, "Zelda")

            typeAndWait(viewModel, " zelda ")
            typeAndWait(viewModel, "ZELDA")

            assertEquals(listOf("zelda:1"), requests)
        }

    @Test
    fun textTooShortToSearchRestoresDiscoverWithoutARequest() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            typeAndWait(viewModel, "hades")

            typeAndWait(viewModel, "h")
            assertEquals(SearchState.Idle, viewModel.state.value)
            typeAndWait(viewModel, "")
            assertEquals(SearchState.Idle, viewModel.state.value)

            assertEquals(listOf("hades:1"), requests)
        }

    @Test
    fun clearingDuringARequestCancelsIt() =
        runTest(dispatcher) {
            val viewModel =
                viewModel { query, page ->
                    delay(1.seconds)
                    respondJson(page(query, page, count = 3))
                }
            viewModel.onQueryChange("doom")
            advanceTimeBy(GameSearchViewModel.DEBOUNCE + 100.milliseconds)
            runCurrent()

            viewModel.onQueryChange("")
            advanceUntilIdle()

            assertEquals(SearchState.Idle, viewModel.state.value)
        }

    @Test
    fun aSlowOlderResponseNeverReplacesANewerOne() =
        runTest(dispatcher) {
            val viewModel =
                viewModel { query, page ->
                    if (query == "doom") delay(5.seconds)
                    respondJson(page(query, page, count = 1))
                }
            viewModel.onSearch("doom")
            runCurrent()
            viewModel.onSearch("hades")
            advanceUntilIdle()

            assertEquals(listOf("hades 1.0"), viewModel.state.value.titles())
        }

    /**
     * The older search's last attempt times out just as the person returns to a recent search shown from memory. The
     * timeout can then reach the older search after its job was cancelled, as a failure rather than a cancellation, so
     * only the check that the query is still current keeps it from replacing the results on screen. Every number of
     * scheduler turns between the timeout and the return is tried, since which one lands in that gap depends on the
     * coroutine library's internals.
     */
    @Test
    fun aTimedOutOlderSearchNeverReplacesARecentOneShownSince() =
        runTest(dispatcher) {
            for (turns in 0..12) {
                var olderAttempts = 0
                lateinit var viewModel: GameSearchViewModel
                viewModel =
                    viewModel { query, page ->
                        if (query == "doom") {
                            olderAttempts++
                            if (olderAttempts == 1 + MAX_RETRIES) {
                                // Registered after this attempt's timeout, so it runs right after the timeout fires.
                                this@runTest.launch {
                                    delay(REQUEST_TIMEOUT)
                                    repeat(turns) { yield() }
                                    viewModel.onSearch("hades")
                                }
                            }
                            awaitCancellation()
                        }
                        respondJson(page(query, page, count = 1))
                    }
                viewModel.onSearch("hades")
                advanceUntilIdle()
                viewModel.onSearch("doom")
                advanceUntilIdle()

                assertEquals(1 + MAX_RETRIES, olderAttempts, "turns=$turns")
                assertEquals(listOf("hades 1.0"), viewModel.state.value.titles(), "turns=$turns")
            }
        }

    @Test
    fun theSearchActionSkipsThePendingPause() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.onQueryChange("portal")
            runCurrent()

            viewModel.onSearch("portal")
            runCurrent()

            assertEquals(listOf("portal:1"), requests)
            assertIs<SearchState.Results>(viewModel.state.value)
            advanceUntilIdle()
            assertEquals(listOf("portal:1"), requests, "the debounced request is not sent as well")
        }

    @Test
    fun aRecentSearchShowsAtOnceUntilItExpires() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            typeAndWait(viewModel, "doom")
            viewModel.loadMore()
            advanceUntilIdle()
            typeAndWait(viewModel, "doom 2")

            viewModel.onQueryChange("doom")
            val restored = assertIs<SearchState.Results>(viewModel.state.value)
            assertEquals(40, restored.games.size, "both loaded pages, with no loading state in between")
            assertEquals(MoreResults.Available, restored.more)
            assertEquals(listOf("doom:1", "doom:2", "doom 2:1"), requests)

            viewModel.loadMore()
            advanceUntilIdle()
            assertEquals("doom:3", requests.last(), "paging continues where it ended")

            typeAndWait(viewModel, "hades")
            advanceTimeBy(GameSearchViewModel.CACHE_LIFETIME + 1.minutes)
            viewModel.onQueryChange("doom")
            assertEquals(SearchState.Loading("doom"), viewModel.state.value)
            advanceUntilIdle()
            assertEquals("doom:1", requests.last())
        }

    @Test
    fun pagesAppendWithoutDuplicatesUntilAShortPage() =
        runTest(dispatcher) {
            val viewModel =
                viewModel { query, page ->
                    when (page) {
                        1 -> respondJson(page(query, page, count = 20))
                        // Repeats the last card of page 1 and ends with a short page.
                        else -> {
                            val cards = listOf(card(query, 1, 19)) + List(5) { card(query, page, it) }
                            respondJson(cards.joinToString(",", "[", "]"))
                        }
                    }
                }
            typeAndWait(viewModel, "mario")

            viewModel.loadMore()
            viewModel.loadMore()
            assertEquals(MoreResults.Loading, assertIs<SearchState.Results>(viewModel.state.value).more)
            advanceUntilIdle()

            val results = assertIs<SearchState.Results>(viewModel.state.value)
            assertEquals(25, results.games.size)
            assertEquals(
                results.games.size,
                results.games
                    .map { it.id }
                    .toSet()
                    .size,
            )
            assertEquals(MoreResults.None, results.more)
            assertEquals(listOf("mario:1", "mario:2"), requests, "one request per page")

            viewModel.loadMore()
            advanceUntilIdle()
            assertEquals(2, requests.size, "nothing loads after the last page")
        }

    @Test
    fun pagingStopsAtTheApiResultLimit() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            typeAndWait(viewModel, "star")

            repeat(15) {
                viewModel.loadMore()
                advanceUntilIdle()
            }

            val results = assertIs<SearchState.Results>(viewModel.state.value)
            assertEquals(GameSearchRepo.MAX_RESULTS, results.games.size)
            assertEquals(MoreResults.None, results.more)
            assertEquals("star:10", requests.last())
        }

    @Test
    fun aNewQueryCancelsPaging() =
        runTest(dispatcher) {
            val viewModel =
                viewModel { query, page ->
                    if (page == 2) delay(5.seconds)
                    respondJson(page(query, page, count = 20))
                }
            typeAndWait(viewModel, "mario")
            viewModel.loadMore()
            runCurrent()

            viewModel.onSearch("zelda")
            advanceUntilIdle()

            val results = assertIs<SearchState.Results>(viewModel.state.value)
            assertEquals("zelda", results.query)
            assertEquals(20, results.games.size)
            assertEquals(MoreResults.Available, results.more)
        }

    @Test
    fun aFailedPageKeepsLoadedResultsAndLoadsAgainOnlyOnRetry() =
        runTest(dispatcher) {
            var failPages = true
            val viewModel =
                viewModel { query, page ->
                    if (page == 2 && failPages) {
                        respondJson("{}", HttpStatusCode.TooManyRequests)
                    } else {
                        respondJson(page(query, page, count = 20))
                    }
                }
            typeAndWait(viewModel, "zelda")

            viewModel.loadMore()
            advanceUntilIdle()
            val failed = assertIs<SearchState.Results>(viewModel.state.value)
            assertEquals(20, failed.games.size)
            assertEquals(MoreResults.Failed(DataError.RateLimited), failed.more)

            viewModel.loadMore()
            advanceUntilIdle()
            assertEquals(listOf("zelda:1", "zelda:2"), requests, "scrolling does not repeat a failed page")

            failPages = false
            viewModel.retry()
            advanceUntilIdle()
            assertEquals(
                40,
                viewModel.state.value
                    .titles()
                    .size,
            )
        }

    @Test
    fun emptyAndFailedSearchesHaveTheirOwnStates() =
        runTest(dispatcher) {
            var available = false
            val viewModel =
                viewModel { query, page ->
                    when {
                        query == "zzqx" -> respondJson("[]")
                        !available -> respondJson("{}", HttpStatusCode.ServiceUnavailable)
                        else -> respondJson(page(query, page, count = 2))
                    }
                }
            typeAndWait(viewModel, "zzqx")
            assertEquals(SearchState.Empty("zzqx"), viewModel.state.value)

            typeAndWait(viewModel, "celeste")
            assertEquals(SearchState.Error("celeste", DataError.Server), viewModel.state.value)

            available = true
            viewModel.retry()
            assertEquals(SearchState.Loading("celeste"), viewModel.state.value)
            advanceUntilIdle()
            assertEquals(
                2,
                viewModel.state.value
                    .titles()
                    .size,
            )
        }

    @Test
    fun theSearchActionRetriesAFailedSearch() =
        runTest(dispatcher) {
            var available = false
            val viewModel =
                viewModel { query, page ->
                    if (available) {
                        respondJson(page(query, page, count = 1))
                    } else {
                        respondJson("{}", HttpStatusCode.BadGateway)
                    }
                }
            typeAndWait(viewModel, "celeste")
            assertIs<SearchState.Error>(viewModel.state.value)

            available = true
            viewModel.onSearch("celeste")
            advanceUntilIdle()

            assertEquals(listOf("celeste 1.0"), viewModel.state.value.titles())
        }

    @Test
    fun cardsShowTheReleaseYearAndSkipGamesWithoutAnId() =
        runTest(dispatcher) {
            val body =
                """[{"id":7,"name":"Doom","first_release_date":742780800},{"name":"No ID"},""" +
                    """{"id":8,"name":"Doom"}]"""
            val viewModel = viewModel { _, _ -> respondJson(body) }
            typeAndWait(viewModel, "doom")

            val results = assertIs<SearchState.Results>(viewModel.state.value)
            assertEquals(listOf(7, 8), results.games.map { it.id })
            assertEquals(GameCardLabel.ReleaseYear(1993), results.games.first().label)
            assertEquals(null, results.games.last().label)
            assertEquals(MoreResults.None, results.more)
        }

    @Test
    fun aSearchReportsHowManyResultsItHadInOneOfThreeRanges() =
        runTest(dispatcher) {
            val counts = mapOf("none" to 0, "one" to 1, "nine" to 9, "ten" to 10, "full" to 20)
            val viewModel = viewModel { query, page -> respondJson(page(query, page, count = counts.getValue(query))) }
            val expected = listOf("0", "1-9", "1-9", "10+", "10+")

            for (query in counts.keys) typeAndWait(viewModel, query)

            assertEquals(expected.map(::searched), analytics.reported)
        }

    @Test
    fun theWordsThatWereSearchedForAreNeverReported() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            typeAndWait(viewModel, "secret zelda words")

            assertEquals(listOf(searched("10+")), analytics.reported)
            assertEquals(false, analytics.reported.toString().contains("zelda"))
        }

    @Test
    fun aFailedSearchReportsNothingAndTheRetryThatSucceedsReportsOnce() =
        runTest(dispatcher) {
            var available = false
            val viewModel =
                viewModel { query, page ->
                    if (available) {
                        respondJson(page(query, page, count = 3))
                    } else {
                        respondJson("{}", HttpStatusCode.BadGateway)
                    }
                }
            typeAndWait(viewModel, "celeste")
            assertEquals(emptyList(), analytics.reported)

            available = true
            viewModel.retry()
            advanceUntilIdle()

            assertEquals(listOf(searched("1-9")), analytics.reported)
        }

    @Test
    fun resultsShownAgainFromMemoryAndFurtherPagesReportNothing() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            typeAndWait(viewModel, "doom")
            analytics.clear()

            viewModel.loadMore()
            advanceUntilIdle()
            typeAndWait(viewModel, "doom 2")
            analytics.clear()
            viewModel.onQueryChange("doom")
            advanceUntilIdle()

            assertEquals(emptyList(), analytics.reported, "the next page and the recent search from memory")
        }

    @Test
    fun aQueryReplacedDuringTheRequestReportsOnlyTheSearchThatIsShown() =
        runTest(dispatcher) {
            val viewModel =
                viewModel { query, page ->
                    if (query == "slow") delay(10.seconds)
                    respondJson(page(query, page, count = if (query == "slow") 15 else 2))
                }
            viewModel.onSearch("slow")
            runCurrent()
            viewModel.onSearch("fast")
            advanceUntilIdle()

            assertEquals(listOf(searched("1-9")), analytics.reported, "not the answer of the replaced query")
        }

    @Test
    fun aSearchStillShowsItsResultsWhenCountingFails() =
        runTest(dispatcher) {
            val client = mockBackendClient(dispatcher) { respondJson(page("q", 1, count = 2)) }
            val viewModel =
                GameSearchViewModel(
                    GameSearchRepo(GamesRemote(client)),
                    dispatcher.scheduler.timeSource,
                    failingAnalytics(),
                )

            typeAndWait(viewModel, "doom")

            assertEquals(
                2,
                viewModel.state.value
                    .titles()
                    .size,
            )
        }

    @Test
    fun aSearchWithoutAnyAnalyticsBehavesAsBefore() =
        runTest(dispatcher) {
            val client = mockBackendClient(dispatcher) { respondJson(page("q", 1, count = 2)) }
            val viewModel =
                GameSearchViewModel(
                    GameSearchRepo(GamesRemote(client)),
                    dispatcher.scheduler.timeSource,
                    analytics = noAnalytics,
                )

            typeAndWait(viewModel, "doom")

            assertEquals(
                2,
                viewModel.state.value
                    .titles()
                    .size,
            )
        }
}
