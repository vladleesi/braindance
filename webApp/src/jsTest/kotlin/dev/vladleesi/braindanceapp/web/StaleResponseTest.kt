// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals

/** An older response never replaces newer state, and repeated presses never double a request. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class StaleResponseTest : FacadeTest() {
    @Test
    fun aSlowResponseForAnOlderSearchNeverReplacesANewerOne() =
        runFacadeTest {
            val search =
                app { request ->
                    when (request.url.parameters["q"]) {
                        // The first query answers long after the second.
                        "zel" -> {
                            delay(SLOW_MS)
                            json("""[{"id":1,"name":"Old answer"}]""")
                        }
                        else -> json("""[{"id":2,"name":"Zelda"}]""")
                    }
                }.search

            search.setText("zel")
            search.submit()
            runCurrent()
            search.setText("zelda")
            search.submit()
            advanceUntilIdle()

            val view = search.state.get()
            assertEquals("zelda", view.query)
            assertEquals(SearchPhase.Results, view.phase)
            assertEquals(listOf("Zelda"), view.games.map { it.title })
            assertEquals("zelda", view.text)
        }

    @Test
    fun typingWaitsForAPauseAndSendsOneRequest() =
        runFacadeTest {
            val search = app { json("""[{"id":2,"name":"Zelda"}]""") }.search

            listOf("ze", "zel", "zeld", "zelda").forEach { text ->
                search.setText(text)
                advanceTimeBy(100)
            }
            advanceUntilIdle()

            assertEquals(1, requestsTo("/v1/games/search"))
            assertEquals("zelda", search.state.get().query)
        }

    @Test
    fun theSearchFieldKeepsAtMostItsMaximumAndTheQueryItsOwnLimit() =
        runFacadeTest {
            val search = app { json("[]") }.search

            search.setText("a".repeat(10_000))
            advanceUntilIdle()

            assertEquals(
                search.maxLength,
                search.state
                    .get()
                    .text.length,
            )
            assertEquals(
                64,
                search.state
                    .get()
                    .query
                    ?.length,
            )
            assertEquals(SearchPhase.Empty, search.state.get().phase)
        }

    @Test
    fun aSlowFirstLoadThatFinishesAfterAVersionSwitchDoesNotOverwriteIt() =
        runFacadeTest {
            val screen =
                app { request ->
                    when (request.url.encodedPath) {
                        "/v1/games/details" ->
                            if (request.url.parameters["id"] == "42") {
                                delay(SLOW_MS)
                                json("""[{"id":42,"name":"Base game"}]""")
                            } else {
                                json("""[{"id":43,"name":"Deluxe Edition"}]""")
                            }
                        else -> json("[]")
                    }
                }.openGame(42).alsoDisposeLater { dispose() }
            runCurrent()

            screen.showVersion(43)
            advanceUntilIdle()

            assertEquals(DetailPhase.Ready, screen.state.get().phase)
            assertEquals(
                "Deluxe Edition",
                screen.state
                    .get()
                    .game
                    ?.name,
            )
        }

    @Test
    fun pressingTryAgainTwiceOnAHomeSectionSendsOneRequest() =
        runFacadeTest {
            var trendingAnswers = 0
            val screen =
                app { request ->
                    if (request.url.encodedPath == "/v1/games/trending") {
                        trendingAnswers++
                        if (trendingAnswers == 1) failure(HttpStatusCode.InternalServerError) else json("[]")
                    } else {
                        json("[]")
                    }
                }.openHome().alsoDisposeLater { dispose() }
            runCurrent()
            assertEquals(
                LoadStatus.Failed,
                screen.state
                    .get()
                    .popular.status,
            )
            val before = requestsTo("/v1/games/trending")

            screen.retry(HomeSection.Popular)
            screen.retry(HomeSection.Popular)
            runCurrent()

            assertEquals(before + 1, requestsTo("/v1/games/trending"))
            assertEquals(
                LoadStatus.Empty,
                screen.state
                    .get()
                    .popular.status,
            )
        }

    @Test
    fun tryAgainOnALoadedSectionSendsNothing() =
        runFacadeTest {
            val screen = app { json("[]") }.openHome().alsoDisposeLater { dispose() }
            runCurrent()
            val before = requests.size

            HomeSection.entries.forEach(screen::retry)
            runCurrent()

            assertEquals(before, requests.size)
        }

    @Test
    fun aListThatFailedToLoadMoreRetriesOnlyOnce() =
        runFacadeTest {
            var pages = 0
            val firstPage = (1..20).joinToString(",", "[", "]") { """{"id":$it,"name":"Game $it"}""" }
            val screen =
                app { request ->
                    pages++
                    when (request.url.parameters["page"]) {
                        null -> json(firstPage)
                        else -> if (pages == 2) failure() else json("[]")
                    }
                }.openList(ListKind.Popular).alsoDisposeLater { dispose() }
            runCurrent()
            assertEquals(LoadStatus.Ready, screen.state.get().phase, "first page: ${requests.joinToString()}")

            screen.loadMore()
            screen.loadMore()
            runCurrent()
            assertEquals(MoreKind.Failed, screen.state.get().more)
            screen.retry()
            screen.retry()
            runCurrent()

            assertEquals(3, requests.size, requests.joinToString())
            assertEquals(MoreKind.None, screen.state.get().more)
        }

    private companion object {
        // Slower than the other answers, and within the client's 5-second timeout, so it does arrive late.
        const val SLOW_MS = 3_000L
    }
}
