// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.games.KnownGames
import dev.vladleesi.braindanceapp.data.games.said
import dev.vladleesi.braindanceapp.data.library.FakeLibraryBackend
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.data.library.Seen
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.ui.common.PagerPhase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val GAME = 7L
private const val OTHER_GAME = 8L
private const val KNOWN_LIST = "5c2f4b3f-1d6e-4f7a-9b8c-0d1e2f3a4b5c"

/** The library's view models over the real repository and a fake backend. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelsTest : ViewModelTest() {
    private val backend = FakeLibraryBackend(dispatcher)
    private val session = MutableStateFlow<AuthState>(AuthState.Unknown)
    private val scope = CoroutineScope(dispatcher + Job())
    private val repository =
        RemoteLibraryRepository(backend.remote, session, endSession = {}, scope = scope, analytics = noAnalytics)

    private fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                block()
            } finally {
                repository.close()
                scope.coroutineContext[Job]?.cancel()
            }
        }

    @Test
    fun aGuestSeesTheGuestStateAndNothingIsRequested() =
        test {
            session.value = AuthState.SignedOut
            val library = LibraryViewModel(LibrarySection.Playing, repository)
            library.load()
            advanceUntilIdle()
            assertEquals(LibraryAccount.SignedOut, library.state.value.account)
            val list = LibraryListViewModel("4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b", repository)
            list.load()
            val game = GameLibraryViewModel(MutableStateFlow(GAME), repository)
            game.load()
            advanceUntilIdle()
            assertEquals(GameLibraryState.SignedOut, game.state.value)
            assertEquals(0, backend.seen.size)
        }

    @Test
    fun aSignedInPageLoadsTheOverviewAndTheFirstPageThenLoadsAgainForAnotherAccount() =
        test {
            session.value = AuthState.SignedIn("ann")
            val library = LibraryViewModel(LibrarySection.Playing, repository)
            library.load()
            advanceUntilIdle()
            val state = library.state.value
            assertEquals(LibraryAccount.SignedIn, state.account)
            assertTrue(state.summary != null && state.pager?.phase == PagerPhase.Ready)
            assertTrue(backend.seen.any { it.path == "v1/me/library/overview" })
            val reads = backend.seen.count { it.path == "v1/me/library" }
            assertEquals(1, reads)
            repository.sessionEnded()
            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()
            assertEquals(2, backend.seen.count { it.path == "v1/me/library" }, "the next account loads its own page")
        }

    @Test
    fun theGamesOfAShelfAndOfAListAreKnownToTheirPages() =
        test {
            session.value = AuthState.SignedIn("ann")
            backend.statuses[GAME] = "playing"
            backend.lists[KNOWN_LIST] = mutableMapOf("name" to "Co-op", "description" to null)
            backend.members[KNOWN_LIST] = mutableSetOf(OTHER_GAME)
            val known = KnownGames()
            LibraryViewModel(LibrarySection.Playing, repository, known).load()
            LibraryListViewModel(KNOWN_LIST, repository, known = known).load()
            advanceUntilIdle()
            assertEquals(said("Game $GAME", null), known[GAME].said())
            assertEquals(said("Game $OTHER_GAME", null), known[OTHER_GAME].said())
        }

    private fun LibraryViewModel.shownIds(): List<Long> =
        state.value.pager
            ?.items
            .orEmpty()
            .map { it.gameId }

    @Test
    fun aGameThatLeavesAFilteredViewLeavesAtOnceAndUndoPutsItBackWhereItWas() =
        test {
            session.value = AuthState.SignedIn("ann")
            backend.statuses[GAME - 1] = "playing"
            backend.statuses[GAME] = "playing"
            backend.statuses[GAME + 1] = "playing"
            val library = LibraryViewModel(LibrarySection.Playing, repository)
            library.load()
            advanceUntilIdle()
            val shelfReads = { backend.seen.count { it.path == "v1/me/library" } }
            val before = library.shownIds()
            assertEquals(setOf(GAME - 1, GAME, GAME + 1), before.toSet())
            assertEquals(
                3,
                library.state.value.pager
                    ?.total,
            )
            val readsBefore = shelfReads()

            repository.setStatus(GAME, LibraryStatus.Completed)
            advanceUntilIdle()

            assertEquals(before - GAME, library.shownIds(), "gone from the Playing page, the others in their places")
            assertEquals(
                2,
                library.state.value.pager
                    ?.total,
                "the total dropped with it",
            )
            assertEquals(readsBefore, shelfReads(), "the change reloaded no page")
            assertEquals(
                2,
                library.state.value.summary
                    ?.counts
                    ?.get(LibraryStatus.Playing),
                "the counts moved at once",
            )
            assertEquals(
                1,
                library.state.value.summary
                    ?.counts
                    ?.get(LibraryStatus.Completed),
            )

            val notice = assertNotNull(repository.notice.value)
            repository.undo(notice.id)
            advanceUntilIdle()
            assertEquals(before, library.shownIds(), "Undo put it back where it was")
            assertEquals(
                3,
                library.state.value.pager
                    ?.total,
            )
            assertEquals(readsBefore, shelfReads(), "Undo reloaded no page either")
        }

    @Test
    fun aStatusChangeKeepsTheGameOnAllGamesAndAMoveToTheCollectionTakesItOffTheWishlist() =
        test {
            session.value = AuthState.SignedIn("ann")
            backend.statuses[GAME] = "playing"
            backend.statuses[GAME + 1] = "wishlist"
            val all = LibraryViewModel(LibrarySection.All, repository)
            val wishlist = LibraryViewModel(LibrarySection.Wishlist, repository)
            all.load()
            wishlist.load()
            advanceUntilIdle()

            repository.setStatus(GAME, LibraryStatus.Dropped)
            advanceUntilIdle()
            assertEquals(listOf(GAME), all.shownIds(), "every status belongs on All games")
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Dropped),
                all.state.value.pager
                    ?.items
                    ?.single()
                    ?.standing,
                "shown with what it is now",
            )

            repository.setStatus(GAME + 1, LibraryStatus.Backlog)
            advanceUntilIdle()
            assertEquals(emptyList(), wishlist.shownIds(), "in the collection now, so off the wishlist")
            assertEquals(
                0,
                wishlist.state.value.pager
                    ?.total,
            )

            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            assertEquals(emptyList(), all.shownIds(), "a removed game leaves the collection")
        }

    @Test
    fun theWishlistButtonWorksOnlyForAGameNotInTheCollection() =
        test {
            session.value = AuthState.SignedIn("ann")
            val game = GameLibraryViewModel(MutableStateFlow(GAME), repository)
            game.load()
            advanceUntilIdle()
            assertEquals(GameLibraryState.NotInLibrary, game.state.value)
            game.toggleWishlist()
            advanceUntilIdle()
            assertEquals(GameLibraryState.OnWishlist, game.state.value)
            assertEquals("wishlist", backend.statuses[GAME])
            game.toggleWishlist()
            advanceUntilIdle()
            assertNull(backend.statuses[GAME])
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            val sent = backend.seen.size
            game.toggleWishlist()
            advanceUntilIdle()
            assertEquals(sent, backend.seen.size, "no wishlist button for a game in the collection")
        }

    @Test
    fun twoWishlistPressesInOneTickEndAsOnePress() =
        test {
            session.value = AuthState.SignedIn("ann")
            val game = GameLibraryViewModel(MutableStateFlow(GAME), repository)
            game.load()
            advanceUntilIdle()
            game.toggleWishlist()
            game.toggleWishlist()
            advanceUntilIdle()
            assertEquals(GameLibraryState.OnWishlist, game.state.value)
            assertEquals("wishlist", backend.statuses[GAME])
            assertEquals(1, backend.requestsLike("PATCH").size, "one save")
            assertEquals(0, backend.requestsLike("DELETE").size)
        }

    @Test
    fun aRefusedRemovalOfOneEditionNeverTouchesTheEditionShownNow() =
        test {
            session.value = AuthState.SignedIn("ann")
            backend.statuses[GAME] = "wishlist"
            backend.statuses[OTHER_GAME] = "playing"
            val gameIds = MutableStateFlow(GAME)
            val game = GameLibraryViewModel(gameIds, repository)
            game.load()
            advanceUntilIdle()
            assertEquals(GameLibraryState.OnWishlist, game.state.value)
            val gate = CompletableDeferred<Unit>()
            backend.gates["DELETE v1/me/library/7"] = gate
            game.toggleWishlist()
            runCurrent()
            gameIds.value = OTHER_GAME
            runCurrent()
            assertEquals(GameLibraryState.InCollection(LibraryStatus.Playing), game.state.value)
            backend.changedElsewhere(GAME, "completed")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals("completed", backend.statuses[GAME], "the first edition keeps what another tab set")
            assertEquals("playing", backend.statuses[OTHER_GAME])
            assertEquals(GameLibraryState.InCollection(LibraryStatus.Playing), game.state.value, "the page shows B")
            val writesToTheOtherEdition = backend.seen.filter { it.path.endsWith("/$OTHER_GAME") && it.method != "GET" }
            assertEquals(emptyList<Seen>(), writesToTheOtherEdition)
        }

    @Test
    fun aPressInTheTickWhenTheEditionSwitchesNeverMovesTheNewEditionToTheWishlist() =
        test {
            session.value = AuthState.SignedIn("ann")
            backend.statuses[OTHER_GAME] = "playing"
            val gameIds = MutableStateFlow(GAME)
            val game = GameLibraryViewModel(gameIds, repository)
            game.load()
            advanceUntilIdle()
            repository.readGame(OTHER_GAME)
            advanceUntilIdle()
            assertEquals(GameLibraryState.NotInLibrary, game.state.value)
            gameIds.value = OTHER_GAME
            game.toggleWishlist()
            advanceUntilIdle()
            assertEquals("playing", backend.statuses[OTHER_GAME], "the game in the collection stays there")
            assertEquals(emptyList<Seen>(), backend.seen.filter { it.method != "GET" })
        }

    @Test
    fun theListFormRefusesBadValuesBeforeAnyRequest() =
        test {
            session.value = AuthState.SignedIn("ann")
            val library = LibraryViewModel(LibrarySection.Lists, repository)
            library.load()
            advanceUntilIdle()
            val before = backend.seen.size
            assertEquals(ListFormProblem.Name, library.createList("", "").problem)
            assertEquals(ListFormProblem.Name, library.createList("   ", "").problem)
            assertEquals(ListFormProblem.Name, library.createList("a".repeat(61), "").problem)
            assertEquals(ListFormProblem.Name, library.createList("bad\nname", "").problem)
            assertEquals(ListFormProblem.Name, library.createList("bad\u0000name", "").problem)
            assertEquals(ListFormProblem.Description, library.createList("Fine", "x".repeat(301)).problem)
            advanceUntilIdle()
            assertEquals(before, backend.seen.size)
            val created = library.createList("  Co-op nights  ", "  ")
            advanceUntilIdle()
            assertNull(created.problem)
            assertEquals("Co-op nights", backend.lists.getValue(created.id!!)["name"])
            assertNull(backend.lists.getValue(created.id!!)["description"], "an empty description is none")
        }

    @Test
    fun theListLimitStopsNewListsInThePickerAndTheForm() =
        test {
            session.value = AuthState.SignedIn("ann")
            val library = LibraryViewModel(LibrarySection.Lists, repository)
            library.load()
            advanceUntilIdle()
            repeat(50) { library.createList("List $it", "") }
            advanceUntilIdle()
            assertEquals(ListFormProblem.AtLimit, library.createList("One too many", "").problem)
            val picker = CollectionPickerViewModel(repository)
            picker.open(GAME)
            advanceUntilIdle()
            val open = assertIs<PickerState.Open>(picker.state.value)
            assertEquals(false, open.canCreateList)
            assertEquals(ListFormProblem.AtLimit, picker.createList("One too many"))
        }

    @Test
    fun aGamePageNamesTheListsTheGameIsOnAndReadsTheirNamesWhenItHasNone() =
        test {
            session.value = AuthState.SignedIn("ann")
            val picker = CollectionPickerViewModel(repository)
            picker.open(GAME)
            advanceUntilIdle()
            assertNull(picker.createList("Roguelikes"))
            advanceUntilIdle()
            val game = GameLibraryViewModel(MutableStateFlow(GAME), repository)
            game.load()
            advanceUntilIdle()
            assertEquals(listOf("Roguelikes"), game.lists.value.map { it.name })
            val elsewhere = GameLibraryViewModel(MutableStateFlow(GAME + 1), repository)
            elsewhere.load()
            advanceUntilIdle()
            assertEquals(emptyList(), elsewhere.lists.value, "a game on no list")
            // A page opened first, as by a link, has no lists' names until it reads them for a game on a list.
            val fresh =
                RemoteLibraryRepository(
                    backend.remote,
                    session,
                    endSession = {},
                    scope = scope,
                    analytics = noAnalytics,
                )
            try {
                val before = overviewReads()
                val linked = GameLibraryViewModel(MutableStateFlow(GAME), fresh)
                linked.load()
                advanceUntilIdle()
                assertEquals(before + 1, overviewReads())
                assertEquals(listOf("Roguelikes"), linked.lists.value.map { it.name })
                val unlisted = GameLibraryViewModel(MutableStateFlow(GAME + 2), fresh)
                unlisted.load()
                advanceUntilIdle()
                assertEquals(before + 1, overviewReads(), "no read for a game on no list")
            } finally {
                fresh.close()
            }
        }

    @Test
    fun thePickerTicksAnyGameOnAListAndMakesAListInPlace() =
        test {
            session.value = AuthState.SignedIn("ann")
            val picker = CollectionPickerViewModel(repository)
            picker.open(GAME)
            advanceUntilIdle()
            assertEquals(GameStanding.NotInLibrary, assertIs<PickerState.Open>(picker.state.value).standing)
            assertNull(picker.createList(" Roguelikes "))
            advanceUntilIdle()
            val open = assertIs<PickerState.Open>(picker.state.value)
            assertTrue(
                open.lists.single().ticked &&
                    open.lists
                        .single()
                        .list.name == "Roguelikes",
            )
            assertEquals(setOf(GAME), backend.members.values.single())
            assertEquals(ListFormProblem.Name, picker.createList(""))
            picker.pickStatus(LibraryStatus.Wishlist)
            advanceUntilIdle()
            assertNull(backend.statuses[GAME], "the wishlist is not a status of the picker")
            picker.pickStatus(LibraryStatus.Paused)
            advanceUntilIdle()
            assertEquals("paused", backend.statuses[GAME])
        }

    @Test
    fun aListThatIsNotInTheOverviewIsNotFound() =
        test {
            session.value = AuthState.SignedIn("ann")
            val id = repository.createList("Temp", null)
            advanceUntilIdle()
            val list = LibraryListViewModel(id, repository)
            list.load()
            advanceUntilIdle()
            assertEquals(
                "Temp",
                list.state.value.header
                    ?.name,
            )
            list.delete()
            advanceUntilIdle()
            assertTrue(list.state.value.notFound, "a deleted list is not found")
            val stranger = LibraryListViewModel("00000000-0000-4000-8000-000000000001", repository)
            stranger.load()
            advanceUntilIdle()
            assertTrue(stranger.state.value.notFound, "an unknown list looks the same")
        }

    private fun overviewReads() = backend.seen.count { it.path == "v1/me/library/overview" }

    private fun shelfReads() = backend.seen.count { it.path == "v1/me/library" }

    @Test
    fun aDirectLoadWithAStoredSessionSendsOneOverviewAndOnePageEvenThoughThePageIsShown() =
        test {
            session.value = AuthState.SignedIn("ann")
            val library = LibraryViewModel(LibrarySection.Playing, repository)
            library.load()
            library.revalidate() // the first show comes right after the load
            advanceUntilIdle()
            assertEquals(1, overviewReads())
            assertEquals(1, shelfReads())
            library.revalidate() // Back to the page: now it asks
            advanceUntilIdle()
            assertEquals(2, overviewReads(), "Back asks whether the overview changed")
        }

    @Test
    fun aSignInThatComesAfterTheFirstShowIsCheckedWhenThePageIsShownAgain() =
        test {
            session.value = AuthState.SignedOut
            val library = LibraryViewModel(LibrarySection.Playing, repository)
            library.load()
            library.revalidate() // the first show, as a guest
            advanceUntilIdle()
            assertEquals(0, overviewReads())
            session.value = AuthState.SignedIn("ann")
            advanceUntilIdle()
            assertEquals(1, overviewReads(), "the sign-in loaded the page")
            library.revalidate() // Back to the page after the sign-in
            advanceUntilIdle()
            assertEquals(2, overviewReads(), "the first Back asks, because the load came after the show")
        }

    @Test
    fun aSessionThatIsStillUnknownAtTheFirstShowIsCheckedOnBack() =
        test {
            val library = LibraryViewModel(LibrarySection.Playing, repository)
            library.load()
            library.revalidate() // Unknown: nothing to ask yet
            advanceUntilIdle()
            session.value = AuthState.SignedIn("ann")
            advanceUntilIdle()
            assertEquals(1, overviewReads())
            assertEquals(1, shelfReads())
            library.revalidate()
            advanceUntilIdle()
            assertEquals(2, overviewReads())
        }

    @Test
    fun anotherAccountThatSignsInWhileThePageStaysCachedIsCheckedOnBack() =
        test {
            session.value = AuthState.SignedIn("ann")
            val library = LibraryViewModel(LibrarySection.Playing, repository)
            library.load()
            library.revalidate()
            advanceUntilIdle()
            repository.sessionEnded()
            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()
            assertEquals(2, overviewReads(), "the new account loaded its own page")
            library.revalidate() // Back to the cached page
            advanceUntilIdle()
            assertEquals(3, overviewReads(), "the first Back asks, because the account changed after the show")
        }

    @Test
    fun aListPageChecksTheFirstBackAfterALateSignInToo() =
        test {
            session.value = AuthState.SignedOut
            val listId = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
            backend.lists[listId] = mutableMapOf("name" to "Co-op", "description" to null)
            val list = LibraryListViewModel(listId, repository)
            list.load()
            list.revalidate()
            advanceUntilIdle()
            session.value = AuthState.SignedIn("ann")
            advanceUntilIdle()
            assertEquals(1, overviewReads())
            list.revalidate()
            advanceUntilIdle()
            assertEquals(2, overviewReads(), "the first Back asks, because the load came after the show")
        }

    @Test
    fun aListPageDoesNotAskTwiceOnItsFirstShow() =
        test {
            session.value = AuthState.SignedIn("ann")
            val listId = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
            backend.lists[listId] = mutableMapOf("name" to "Co-op", "description" to null)
            val list = LibraryListViewModel(listId, repository)
            list.load()
            list.revalidate()
            advanceUntilIdle()
            assertEquals(1, overviewReads())
            assertEquals(1, backend.seen.count { it.path == "v1/me/lists/$listId/games" })
        }
}
