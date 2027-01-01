// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.games.GameDetailsRepo
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.games.said
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** What a game's page has before its details arrive: the name and cover from the list that led to it. */
class GamePreviewTest : ViewModelTest() {
    private var answer = "[]"
    private var status = HttpStatusCode.OK
    private var lists = LIST
    private val remote =
        GamesRemote(
            mockBackendClient(dispatcher) { request ->
                if (request.url.encodedPath == "/v1/games/details") respondJson(answer, status) else respondJson(lists)
            },
        )

    private fun page(id: Int) = GameDetailsViewModel(gameId = id, gameDetailsRepo = GameDetailsRepo(remote))

    private fun GameDetailsViewModel.preview() = assertIs<GameDetailsState.Loading>(gameDetailsState.value).preview

    @Test
    fun theFirstStateHasTheNameAndTheCoverOfTheListBeforeAnyRequest() =
        runTest(dispatcher) {
            remote.mostAnticipated(pageSize = 2)
            val preview = assertNotNull(page(42).preview())
            assertEquals("Listed", preview.name)
            assertEquals("https://images.igdb.com/igdb/image/upload/t_720p/co1.webp", preview.coverImageUrl)
            assertEquals(42, preview.releaseId)
            assertNull(page(43).preview(), "a game no list has shown")
        }

    @Test
    fun everyListTellsWhatItShows() =
        runTest(dispatcher) {
            val requests: List<suspend () -> Unit> =
                listOf(
                    { remote.eventGames(1) },
                    { remote.recommendations(1) },
                    { remote.mostAnticipated(1) },
                    { remote.search("q", 1, 1) },
                    { remote.trendingNow() },
                    { remote.allTime() },
                    { remote.releasingThisWeek() },
                    { remote.popularByPlatform("pc") },
                )
            requests.forEachIndexed { index, request ->
                remote.known.remember(42L, "Before $index", null)
                request()
                assertEquals("Listed", remote.known[42]?.name, "list $index")
            }
        }

    @Test
    fun theDetailsReplaceThePreviewAndTellOfTheirRelatives() =
        runTest(dispatcher) {
            remote.allTime()
            lists = "[]"
            answer = """[{"id":42,"name":"Loaded","family":{"extras":[{"id":50,"name":"Extra"}]}}]"""
            val viewModel = page(42)
            viewModel.load()
            advanceUntilIdle()
            assertEquals(
                "Loaded",
                assertIs<GameDetailsState.Success>(viewModel.gameDetailsState.value).gameDetails.name,
            )
            assertEquals("Extra", page(50).preview()?.name)
            assertEquals("Loaded", page(42).preview()?.name)
        }

    @Test
    fun thePageKeepsAPicturesPlaceUnlessItIsKnownToHaveNone() =
        runTest(dispatcher) {
            lists =
                """[{"id":1,"name":"Unknown"},{"id":2,"name":"Has one","has_backdrop":true},
                {"id":3,"name":"Has none","has_backdrop":false,"status":"early_access"}]"""
            remote.allTime()
            assertEquals(true, page(1).preview()?.expectsBackdrop)
            assertEquals(true, page(2).preview()?.expectsBackdrop)
            val none = page(3).preview()
            assertEquals(false, none?.expectsBackdrop)
            assertEquals(listOf<GameBadge>(GameBadge.Status.EarlyAccess), none?.badges)

            remote.known.remember(4L, "Adult", null, adult = true)
            val adult = page(4).preview()
            assertEquals(false, adult?.expectsBackdrop)
            assertEquals(listOf<GameBadge>(GameBadge.Adult), adult?.badges)
        }

    @Test
    fun aLoadedPageKnowsItsPictureForTheNextTime() =
        runTest(dispatcher) {
            answer = """[{"id":42,"name":"Loaded","status":"early_access"}]"""
            remote.gameDetails(42)
            assertEquals(said("Loaded", null, hasBackdrop = false, status = "early_access"), remote.known[42].said())
        }

    @Test
    fun aPageOpensTheSecondTimeWithTheCoverAndTheLabelsItHad() =
        runTest(dispatcher) {
            val edition =
                """[{"id":8,"name":"Boxed","kind":"edition","canonical_id":5,"canonical":{"id":5,"name":"Base",
                "cover":{"id":1,"url":"//images.igdb.com/igdb/image/upload/t_thumb/co5.jpg"}}}]"""
            for (details in listOf(edition, """[{"id":8,"name":"Adult one","adult":true}]""")) {
                answer = details
                val first = page(8)
                first.load()
                advanceUntilIdle()
                val shown = assertIs<GameDetailsState.Success>(first.gameDetailsState.value).gameDetails
                val preview = page(8).preview()
                assertEquals(shown.coverImageUrl, preview?.coverImageUrl)
                assertEquals(shown.badges, preview?.badges)
            }
        }

    @Test
    fun aFailureKeepsThePreviewAndAGoneGameDoesNot() =
        runTest(dispatcher) {
            remote.allTime()
            status = HttpStatusCode.InternalServerError
            val viewModel = page(42)
            viewModel.load()
            advanceUntilIdle()
            val failed = assertIs<GameDetailsState.Error>(viewModel.gameDetailsState.value)
            assertIs<DataError>(failed.error)
            assertEquals("Listed", failed.preview?.name)

            status = HttpStatusCode.OK
            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(GameDetailsState.NotFound, viewModel.gameDetailsState.value)
        }

    private companion object {
        const val LIST =
            """[{"id":42,"name":"Listed",""" +
                """"cover":{"id":1,"url":"//images.igdb.com/igdb/image/upload/t_thumb/co1.jpg"}}]"""
    }
}
