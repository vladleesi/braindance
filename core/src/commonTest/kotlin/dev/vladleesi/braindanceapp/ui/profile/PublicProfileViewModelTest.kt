// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.profile.ProfileSamples
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.ui.common.PagerMore
import dev.vladleesi.braindanceapp.ui.common.PagerPhase
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A public profile page: who sees what, the states a read can end in, and how a tab pages. */
class PublicProfileViewModelTest : ViewModelTest() {
    private val listId = "023d5693-5992-432a-9e19-5ad39c7a76fc"

    private suspend fun TestScope.open(
        harness: ProfileHarness,
        handle: String = "ann_plays",
        section: UserSection = UserSection.Overview,
        list: String? = null,
    ): PublicProfileViewModel {
        harness.restore()
        val viewModel = PublicProfileViewModel(handle, section, list, harness.profiles, harness.auth)
        viewModel.load()
        advanceUntilIdle()
        return viewModel
    }

    private fun ProfileHarness.serveSamples() {
        answers["/v1/profiles/ann_plays"] = { HttpStatusCode.OK to ProfileSamples.OVERVIEW }
        answers["/v1/profiles/ann_plays/games"] = { request ->
            HttpStatusCode.OK to
                if (request.url.parameters["cursor"] ==
                    null
                ) {
                    ProfileSamples.GAMES_PAGE_ONE
                } else {
                    ProfileSamples.GAMES_PAGE_TWO
                }
        }
        answers["/v1/profiles/ann_plays/wishlist"] = { HttpStatusCode.OK to ProfileSamples.WISHLIST }
        answers["/v1/profiles/ann_plays/lists"] = { HttpStatusCode.OK to ProfileSamples.LISTS }
        answers["/v1/profiles/ann_plays/lists/$listId"] = { HttpStatusCode.OK to ProfileSamples.LIST }
    }

    private fun PublicProfileViewModel.ready() = assertIs<PublicProfileState.Ready>(state.value)

    @Test
    fun aVisitorSeesTheOverviewWithoutAnyAccountRequest() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val state = open(harness).ready()

            assertEquals("Ann", state.overview.header.name)
            assertFalse(state.isOwn)
            assertEquals(listOf("GET /v1/profiles/ann_plays"), harness.paths())
            assertTrue(harness.requests.none { it.headers.contains("Authorization") })
        }

    @Test
    fun theSignedInOwnerOfTheProfileGetsTheOwnerView() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "ann_PLAYS", publicProfile = true)
            harness.serveSamples()

            assertTrue(open(harness).ready().isOwn, "the handle matches in any letter case")
        }

    @Test
    fun aSignedInPlayerLookingAtSomeoneElseIsAVisitor() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "someone_else", publicProfile = true)
            harness.serveSamples()

            assertFalse(open(harness).ready().isOwn)
        }

    @Test
    fun aProfileThatCannotBeOpenedIsNotAvailableWhateverTheReason() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            val viewModel = open(harness, "nobody_here")

            assertEquals(PublicProfileState.NotAvailable, viewModel.state.value)
        }

    @Test
    fun theOwnerOfAPrivateProfileSeesTheirNoticeAndEveryoneElseNotAvailable() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "Ann_Plays", displayName = "Ann", publicProfile = false)

            val own = assertIs<PublicProfileState.OwnPrivate>(open(harness).state.value)
            assertEquals("Ann", own.profile.displayName)

            val other = ProfileHarness(dispatcher)
            other.mine = ProfileHarness.OwnState(handle = "someone_else", publicProfile = false)
            assertEquals(PublicProfileState.NotAvailable, open(other).state.value)
        }

    @Test
    fun aModerationHiddenOwnProfileIsNotAvailableToItsOwnerToo() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "ann_plays", publicProfile = true, hidden = true)

            assertEquals(PublicProfileState.NotAvailable, open(harness).state.value)
        }

    @Test
    fun theOwnerViewWaitsForTheSessionInsteadOfSayingNotAvailable() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "ann_plays", publicProfile = false)
            // The session is not read yet, so who is looking is not known.
            val viewModel =
                PublicProfileViewModel("ann_plays", UserSection.Overview, null, harness.profiles, harness.auth)
            viewModel.load()
            advanceUntilIdle()
            assertEquals(PublicProfileState.Loading, viewModel.state.value)

            harness.restore()
            advanceUntilIdle()
            assertIs<PublicProfileState.OwnPrivate>(viewModel.state.value)
        }

    @Test
    fun aFailedReadSaysWhyAndTryAgainReadsAgain() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.answers["/v1/profiles/ann_plays"] =
                { HttpStatusCode.TooManyRequests to ProfileHarness.error("rate_limited") }
            val viewModel = open(harness)
            assertEquals(PublicProfileState.Failed(LibraryReadFailure.TooManyRequests), viewModel.state.value)

            harness.serveSamples()
            viewModel.retry()
            advanceUntilIdle()
            assertIs<PublicProfileState.Ready>(viewModel.state.value)
        }

    @Test
    fun aRateLimitIsNeverShownAsAPrivateProfile() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.answers["/v1/profiles/ann_plays"] =
                { HttpStatusCode.TooManyRequests to ProfileHarness.error("rate_limited") }
            harness.answers["/v1/profiles/ann_plays/games"] =
                { HttpStatusCode.TooManyRequests to ProfileHarness.error("rate_limited") }

            assertTrue(open(harness).state.value !is PublicProfileState.NotAvailable)
        }

    @Test
    fun theGamesTabPagesWithOneSizeAndTheSameStatusAndSort() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val viewModel = open(harness, section = UserSection.Games)
            viewModel.setSort(LibrarySort.Name)
            advanceUntilIdle()
            viewModel.loadMore()
            advanceUntilIdle()

            val games = viewModel.ready().games
            assertEquals(6, games.total)
            assertEquals(4, games.items.size)
            assertEquals(PagerMore.Available, games.more)
            val pages = harness.requests.filter { it.url.encodedPath.endsWith("/games") }
            val withCursor = pages.last()
            assertTrue(withCursor.url.parameters["cursor"] != null)
            assertEquals(
                listOf("name", "50"),
                listOf(withCursor.url.parameters["sort"], withCursor.url.parameters["limit"]),
            )
            assertEquals(pages.first().url.parameters["limit"], withCursor.url.parameters["limit"])
        }

    @Test
    fun aStatusChipReadsTheFirstPageAgainWithThatStatus() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val viewModel = open(harness, section = UserSection.Games)

            viewModel.setStatus(LibraryStatus.Playing)
            advanceUntilIdle()

            assertEquals(LibraryStatus.Playing, viewModel.ready().status)
            assertEquals(
                "playing",
                harness.requests
                    .last { it.url.encodedPath.endsWith("/games") }
                    .url.parameters["status"],
            )
            assertNull(
                harness.requests
                    .last { it.url.encodedPath.endsWith("/games") }
                    .url.parameters["cursor"],
                "a new filter starts at the first page",
            )
            // A chip on any other tab changes nothing.
            val wishlist = open(harness, section = UserSection.Wishlist)
            wishlist.setStatus(LibraryStatus.Dropped)
            assertNull(wishlist.ready().status)
        }

    @Test
    fun theWishlistAndTheListsTabsReadTheirOwnRoutes() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val wishlist = open(harness, section = UserSection.Wishlist)
            assertEquals(
                2,
                wishlist
                    .ready()
                    .wishlist.items.size,
            )
            assertNull(
                wishlist
                    .ready()
                    .wishlist.items
                    .first()
                    .status,
            )
            val lists = open(harness, section = UserSection.Lists)
            assertEquals(
                listOf("Cozy games"),
                lists
                    .ready()
                    .lists.items
                    .map { it.name },
            )
            assertEquals(PagerPhase.Ready, lists.ready().lists.phase)
        }

    @Test
    fun oneListOpensInsideTheProfileWithItsHeaderFromTheFirstPage() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val viewModel = open(harness, section = UserSection.Lists, list = listId)

            val state = viewModel.ready()
            val shown = assertIs<OpenList.Shown>(state.list)
            assertEquals("Cozy games", shown.list.name)
            assertEquals(listOf(1L, 3L), state.games.items.map { it.gameId })
            assertEquals(
                "list",
                harness.requests
                    .last { it.url.encodedPath.endsWith(listId) }
                    .url.parameters["sort"],
            )
        }

    private val shortAddress = listId.take(8)
    private val firstListPage =
        ProfileSamples.LIST
            .replace("\"next_cursor\":null", "\"next_cursor\":\"c1\"")
            .replace("\"updated_on\":\"2026-12-02\"", "\"updated_on\":\"2026-12-02\",\"short_id\":\"$shortAddress\"")
    private val laterListPage =
        "{\"items\":[{\"igdb_game_id\":5,\"name\":\"Game 5\"}],\"total\":3,\"next_cursor\":null}"

    /** A list opened by its first 8 characters, whose first page has a next page that only the whole ID can read. */
    private fun ProfileHarness.serveListByShortAddress(later: (HttpRequestData) -> Pair<HttpStatusCode, String>) {
        serveSamples()
        answers["/v1/profiles/ann_plays/lists/$shortAddress"] = { request ->
            if (request.url.parameters["cursor"] == null) {
                HttpStatusCode.OK to firstListPage
            } else {
                HttpStatusCode.NotFound to ProfileSamples.NOT_AVAILABLE
            }
        }
        answers["/v1/profiles/ann_plays/lists/$listId"] = later
    }

    @Test
    fun laterPagesOfAListAskForTheWholeIdTheFirstPageNamedAndNeverTheAddressThatWasOpened() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveListByShortAddress { HttpStatusCode.OK to laterListPage }
            val viewModel = open(harness, section = UserSection.Lists, list = shortAddress)
            assertEquals(listId, assertIs<OpenList.Shown>(viewModel.ready().list).list.id)
            assertEquals(shortAddress, assertIs<OpenList.Shown>(viewModel.ready().list).list.linkId)

            viewModel.loadMore()
            advanceUntilIdle()

            val listRequests = harness.requests.filter { "/lists/" in it.url.encodedPath }
            assertEquals(
                listOf("/v1/profiles/ann_plays/lists/$shortAddress", "/v1/profiles/ann_plays/lists/$listId"),
                listRequests.map { it.url.encodedPath },
            )
            assertEquals("c1", listRequests.last().url.parameters["cursor"])
            assertEquals(
                listOf(1L, 3L, 5L),
                viewModel
                    .ready()
                    .games.items
                    .map { it.gameId },
            )
            assertEquals(PagerMore.None, viewModel.ready().games.more)
        }

    @Test
    fun aRetryOfAFailedLaterPageAsksAgainWithTheWholeIdAndOnlyWhenAsked() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            var answered = 0
            harness.serveListByShortAddress {
                if (answered++ == 0) {
                    HttpStatusCode.TooManyRequests to ProfileSamples.NOT_AVAILABLE
                } else {
                    HttpStatusCode.OK to laterListPage
                }
            }
            val viewModel = open(harness, section = UserSection.Lists, list = shortAddress)
            viewModel.loadMore()
            advanceUntilIdle()
            assertIs<PagerMore.Failed>(viewModel.ready().games.more)
            assertEquals(1, answered, "nothing asks again by itself")

            viewModel.retry()
            advanceUntilIdle()

            assertEquals(2, answered)
            assertEquals(
                listOf(1L, 3L, 5L),
                viewModel
                    .ready()
                    .games.items
                    .map { it.gameId },
            )
            assertEquals(
                listOf("c1", "c1"),
                harness.requests.filter { it.url.encodedPath.endsWith(listId) }.map { it.url.parameters["cursor"] },
            )
        }

    @Test
    fun aCursorTheApiRefusesIsNeverAskedWithAgainAndTheListReadsFromItsFirstPageInstead() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveListByShortAddress {
                HttpStatusCode.BadRequest to
                    "{\"error\":{\"code\":\"invalid_cursor\",\"message\":\"Invalid request\",\"request_id\":\"r\"}}"
            }
            val viewModel = open(harness, section = UserSection.Lists, list = shortAddress)

            viewModel.loadMore()
            advanceUntilIdle()

            val listRequests = harness.requests.filter { "/lists/" in it.url.encodedPath }
            assertEquals(
                listOf(shortAddress to null, listId to "c1", shortAddress to null),
                listRequests.map { it.url.encodedPath.substringAfterLast('/') to it.url.parameters["cursor"] },
                "the refused cursor is asked once, and then the list starts over",
            )
            assertEquals(
                listOf(1L, 3L),
                viewModel
                    .ready()
                    .games.items
                    .map { it.gameId },
            )
            assertEquals(PagerMore.Available, viewModel.ready().games.more)
            advanceUntilIdle()
            assertEquals(3, harness.requests.count { "/lists/" in it.url.encodedPath }, "and nothing loops")
        }

    /** The app's grid asks for more by itself near its end, so an API that refuses every cursor must end the asking. */
    @Test
    fun anApiThatRefusesEveryCursorIsNotAskedWithoutEndByAGridThatPagesByItself() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveListByShortAddress {
                HttpStatusCode.BadRequest to
                    "{\"error\":{\"code\":\"invalid_cursor\",\"message\":\"Invalid request\",\"request_id\":\"r\"}}"
            }
            val viewModel = open(harness, section = UserSection.Lists, list = shortAddress)
            var asked = 0
            val grid =
                launch {
                    viewModel.state.collect {
                        val more = (it as? PublicProfileState.Ready)?.games?.more
                        if (more == PagerMore.Available && asked < 20) {
                            asked += 1
                            viewModel.loadMore()
                        }
                    }
                }
            advanceUntilIdle()
            grid.cancel()

            val cursors =
                harness.requests
                    .filter { "/lists/" in it.url.encodedPath }
                    .map { it.url.parameters["cursor"] }
            assertEquals(listOf(null, "c1", null, "c1"), cursors, "the list starts over once, then the asking ends")
            assertIs<PagerMore.Failed>(viewModel.ready().games.more)
        }

    @Test
    fun aListThatIsPrivateOrUnknownIsNotAvailableAndTheProfileStays() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            harness.answers.remove("/v1/profiles/ann_plays/lists/$listId")
            val viewModel = open(harness, section = UserSection.Lists, list = listId)

            assertEquals(OpenList.NotAvailable, viewModel.ready().list)
            assertEquals(
                "Ann",
                viewModel
                    .ready()
                    .overview.header.name,
            )
        }

    @Test
    fun anotherTabReadsOnlyItsOwnPartAndTheHeaderStays() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val viewModel = open(harness)
            val states = mutableListOf<PublicProfileState>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect(states::add) }

            viewModel.show(UserSection.Games)
            advanceUntilIdle()
            viewModel.show(UserSection.Wishlist)
            advanceUntilIdle()

            assertEquals(
                listOf("", "/games", "/wishlist").map { "GET /v1/profiles/ann_plays$it" },
                harness.paths().map { it.substringBefore('?') },
            )
            assertTrue(states.all { it is PublicProfileState.Ready }, "the profile is never taken off the page")
            assertEquals(UserSection.Wishlist, viewModel.ready().tab)
        }

    @Test
    fun aTabShownAgainKeepsItsGamesItsChipAndItsSortAndReadsNothing() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val viewModel = open(harness, section = UserSection.Games)
            viewModel.setStatus(LibraryStatus.Playing)
            viewModel.setSort(LibrarySort.Name)
            viewModel.loadMore()
            advanceUntilIdle()
            viewModel.show(UserSection.Wishlist)
            viewModel.setSort(LibrarySort.Release)
            advanceUntilIdle()
            val before = viewModel.ready()
            val read = harness.requests.size

            viewModel.show(UserSection.Games)
            advanceUntilIdle()

            val after = viewModel.ready()
            assertEquals(before.games, after.games)
            assertEquals(LibrarySort.Name, after.games.sort)
            assertEquals(LibrarySort.Release, after.wishlist.sort, "each tab has a sort of its own")
            assertEquals(LibraryStatus.Playing, after.status)
            assertEquals(read, harness.requests.size)
        }

    @Test
    fun theOwnersTabIsReadAgainBehindWhatItShowsButNotAfterBack() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "ann_plays", publicProfile = true)
            harness.serveSamples()
            val viewModel = open(harness, section = UserSection.Games)
            viewModel.show(UserSection.Lists)
            advanceUntilIdle()
            val read = harness.requests.size

            viewModel.show(UserSection.Games, back = true)
            advanceUntilIdle()
            assertEquals(read, harness.requests.size)

            // The overview fails this time, and the games answer.
            harness.answers["/v1/profiles/ann_plays"] =
                { HttpStatusCode.TooManyRequests to ProfileHarness.error("rate_limited") }
            val games = viewModel.ready().games.items
            viewModel.show(UserSection.Games)
            runCurrent()
            assertEquals(games, viewModel.ready().games.items, "the games stay while they are read again")
            advanceUntilIdle()
            assertEquals(read + 2, harness.requests.size)
            assertIs<PublicProfileState.Ready>(viewModel.state.value)
        }

    @Test
    fun aTabThatFailedIsReadAgainWhenItShowsAgain() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            harness.answers["/v1/profiles/ann_plays/wishlist"] =
                { HttpStatusCode.TooManyRequests to ProfileHarness.error("rate_limited") }
            val viewModel = open(harness)
            viewModel.show(UserSection.Wishlist)
            advanceUntilIdle()
            assertIs<PagerPhase.Failed>(viewModel.ready().wishlist.phase)

            viewModel.show(UserSection.Overview)
            harness.serveSamples()
            viewModel.show(UserSection.Wishlist)
            advanceUntilIdle()
            assertEquals(PagerPhase.Ready, viewModel.ready().wishlist.phase)
        }

    @Test
    fun aProfileTurnedPrivateGoesWhenItIsReadAgain() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val viewModel = open(harness)

            harness.answers.remove("/v1/profiles/ann_plays")
            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(PublicProfileState.NotAvailable, viewModel.state.value)
        }

    @Test
    fun anOwnerWhoTurnedTheirProfileOffGetsTheirNoticeOnTheNextTab() =
        runTest(dispatcher) {
            for (next in listOf(UserSection.Games, UserSection.Wishlist)) {
                val harness = ProfileHarness(dispatcher)
                harness.mine = ProfileHarness.OwnState(handle = "ann_plays", publicProfile = true)
                harness.serveSamples()
                val viewModel = open(harness, section = UserSection.Games)
                val states = mutableListOf<PublicProfileState>()
                val watching =
                    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                        viewModel.state.collect(states::add)
                    }

                harness.mine = harness.mine.copy(publicProfile = false)
                harness.answers.clear()
                viewModel.show(next)
                advanceUntilIdle()

                assertIs<PublicProfileState.OwnPrivate>(viewModel.state.value, "after $next")
                assertFalse(PublicProfileState.NotAvailable in states, "their own profile is never \"not available\"")
                watching.cancel()
            }
        }

    @Test
    fun aVisitorsNextTabOfAProfileTurnedOffSaysThatItIsNotAvailable() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val viewModel = open(harness)

            harness.answers.clear()
            viewModel.show(UserSection.Wishlist)
            advanceUntilIdle()

            assertEquals(PublicProfileState.NotAvailable, viewModel.state.value)
        }

    @Test
    fun aPartThatWasTurnedOffLeavesTheProfileWithoutItsTab() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val viewModel = open(harness)
            assertNotNull(viewModel.ready().overview.wishlist)
            val withoutWishlist =
                """{"handle":"Ann_Plays","display_name":"Ann","bio":null,"joined":"2026-12","games":null,""" +
                    """"wishlist":null,"lists":{"count":0,"items":[]}}"""

            harness.answers.remove("/v1/profiles/ann_plays/wishlist")
            harness.answers["/v1/profiles/ann_plays"] = { HttpStatusCode.OK to withoutWishlist }
            viewModel.show(UserSection.Wishlist)
            advanceUntilIdle()

            assertNull(viewModel.ready().overview.wishlist)
            assertEquals(
                listOf("", "/wishlist", "").map { "GET /v1/profiles/ann_plays$it" },
                harness.paths().map { it.substringBefore('?') },
                "the overview is read again once, and nothing keeps asking",
            )
        }

    @Test
    fun theOwnersFirstLookAtATabAlsoReadsTheHeaderAgain() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "ann_plays", publicProfile = true)
            harness.serveSamples()
            val viewModel = open(harness)

            harness.answers["/v1/profiles/ann_plays"] =
                { HttpStatusCode.OK to ProfileSamples.OVERVIEW.replace("\"Ann\"", "\"Anna\"") }
            viewModel.show(UserSection.Games)
            advanceUntilIdle()

            assertEquals(
                "Anna",
                viewModel
                    .ready()
                    .overview.header.name,
            )
        }

    @Test
    fun aSlowOlderAnswerNeverReplacesANewerHeader() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher, signedIn = false)
            harness.serveSamples()
            val viewModel = open(harness)

            val slow = CompletableDeferred<Unit>()
            harness.profileGate = slow
            viewModel.refresh()
            runCurrent()
            harness.profileGate = null
            harness.answers["/v1/profiles/ann_plays"] =
                { HttpStatusCode.OK to ProfileSamples.OVERVIEW.replace("\"Ann\"", "\"Anna\"") }
            viewModel.refresh()
            // No time passes, or the slow request would end in a timeout instead of an answer.
            runCurrent()
            slow.complete(Unit)
            runCurrent()

            val header = viewModel.ready().overview.header
            assertEquals("Anna", header.name)
        }

    @Test
    fun signingOutOnAnOwnProfileTakesTheOwnerViewAway() =
        runTest(dispatcher) {
            val harness = ProfileHarness(dispatcher)
            harness.mine = ProfileHarness.OwnState(handle = "ann_plays", publicProfile = true)
            harness.serveSamples()
            val viewModel = open(harness)
            assertTrue(viewModel.ready().isOwn)

            harness.signOut()
            advanceUntilIdle()
            assertFalse(viewModel.ready().isOwn)
        }
}
