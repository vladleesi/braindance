// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryBackend
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ListRequest
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.data.library.Reply
import dev.vladleesi.braindanceapp.data.library.ShelfRequest
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.ui.account.offset
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val GAME = 7L
private const val OTHER_GAME = 8L
private const val LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val PATCH_GAME = "PATCH v1/me/library/7"

// 23:30 UTC on December 14: December 15 at UTC+1 and December 14 at UTC-5. The list's date is another day.
private const val SHELF_ADDED_AT = FakeLibraryBackend.SERVER_ADDED_AT
private const val LIST_ADDED_AT = "2026-11-02T08:00:00.500000Z"
private val ShelfDayAhead = LocalDate(2026, 12, 15)
private val ShelfDayBehind = LocalDate(2026, 12, 14)
private val ListDay = LocalDate(2026, 11, 2)

// What the fake server writes for a row it dates again: 2026-12-17T00:00:0n.654321Z, the 17th at UTC+1.
private val ServerRedatedDay = LocalDate(2026, 12, 17)

/**
 * The day a library row says its game was added: which date each page reads, in which zone, and when the row has
 * none. They run over the real repository and a fake backend that writes dates as the server does.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryAddedDateTest : ViewModelTest() {
    private val backend = FakeLibraryBackend(dispatcher)
    private val session = MutableStateFlow<AuthState>(AuthState.SignedIn("ann"))
    private val scope = CoroutineScope(dispatcher + Job())
    private val repository =
        RemoteLibraryRepository(backend.remote, session, endSession = {}, scope = scope, analytics = noAnalytics)
    private var zone = offset(1)

    private fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                backend.shelfAddedAt[GAME] = SHELF_ADDED_AT
                block()
            } finally {
                repository.close()
                scope.coroutineContext[Job]?.cancel()
            }
        }

    private fun TestScope.shelf(section: LibrarySection = LibrarySection.All): LibraryViewModel {
        val library = LibraryViewModel(section, repository) { zone }
        library.load()
        advanceUntilIdle()
        return library
    }

    private fun TestScope.listPage(vararg games: Long = longArrayOf(GAME)): LibraryListViewModel {
        backend.lists[LIST] = mutableMapOf("name" to "Co-op", "description" to null)
        backend.members[LIST] = games.toMutableSet()
        games.forEach { backend.listAddedAt[LIST to it] = LIST_ADDED_AT }
        val list = LibraryListViewModel(LIST, repository) { zone }
        list.load()
        advanceUntilIdle()
        return list
    }

    private fun LibraryViewModel.days(): List<LocalDate?> =
        state.value.pager
            ?.items
            .orEmpty()
            .map { it.addedOn }

    private fun LibraryListViewModel.days(): List<LocalDate?> =
        state.value.pager.items
            .map { it.addedOn }

    private fun TestScope.holdWrite() {
        backend.gates[PATCH_GAME] = CompletableDeferred()
        runCurrent()
    }

    private fun TestScope.answerHeldWrite() {
        backend.gates.getValue(PATCH_GAME).complete(Unit)
        backend.gates.remove(PATCH_GAME)
        advanceUntilIdle()
    }

    private fun rejectWrites() {
        backend.intercept = { call ->
            FakeLibraryBackend.error(HttpStatusCode.Conflict, "library_full").takeIf { call.method == "PATCH" }
        }
    }

    @Test
    fun aShelfRowSaysTheDayItWasAddedInTheDeviceZoneWhenTheReadWrittenSixFractionDigits() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            assertEquals(listOf(ShelfDayAhead), library.days(), "23:30 UTC is already the 15th at UTC+1")

            zone = offset(-5)
            repository.setStatus(GAME, LibraryStatus.Completed) // any state emission asks the zone again
            advanceUntilIdle()
            assertEquals(listOf(ShelfDayBehind), library.days(), "and still the 14th at UTC-5")
        }

    @Test
    fun aListRowSaysTheDayTheGameJoinedTheListAndNotTheDayItJoinedTheLibrary() =
        test {
            backend.statuses[GAME] = "playing"
            val list = listPage()
            assertEquals(listOf(ListDay), list.days())
            assertEquals(listOf(ShelfDayAhead), shelf().days(), "the shelf of the same game has its own date")
        }

    @Test
    fun aListGameThatIsNotInTheLibraryKeepsItsListDate() =
        test {
            val list = listPage(GAME, OTHER_GAME)
            val rows = list.state.value.pager.items
            assertEquals(GameStanding.NotInLibrary, rows.first { it.gameId == GAME }.standing)
            assertEquals(listOf(ListDay, ListDay), rows.map { it.addedOn })
        }

    @Test
    fun aStatusChangeInsideTheCollectionKeepsTheReadsDateInFlightAppliedAndRejected() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            holdWrite()
            repository.setStatus(GAME, LibraryStatus.Completed)
            runCurrent()
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Completed),
                library.state.value.pager
                    ?.items
                    ?.single()
                    ?.standing,
                "the change is in flight and shows",
            )
            assertEquals(listOf(ShelfDayAhead), library.days(), "in flight")
            answerHeldWrite()
            assertEquals(listOf(ShelfDayAhead), library.days(), "applied")

            rejectWrites()
            holdWrite()
            repository.setStatus(GAME, LibraryStatus.Backlog)
            runCurrent()
            assertEquals(listOf(ShelfDayAhead), library.days(), "a change the server is about to reject")
            answerHeldWrite()
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Completed),
                library.state.value.pager
                    ?.items
                    ?.single()
                    ?.standing,
                "rejected and reverted",
            )
            assertEquals(listOf(ShelfDayAhead), library.days(), "rejected and reverted")
        }

    @Test
    fun aGameMovedToTheWishlistHasNoDateUntilTheNextReadEvenWhenTheMoveIsUndone() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            holdWrite()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            assertEquals(emptyList<LocalDate?>(), library.days(), "in flight: off All games, its date with it")
            answerHeldWrite()
            assertEquals(emptyList<LocalDate?>(), library.days(), "applied")
            repository.undo(checkNotNull(repository.notice.value).id)
            advanceUntilIdle()
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Playing),
                library.state.value.pager
                    ?.items
                    ?.single()
                    ?.standing,
                "the undo reached the server, which dated the game again",
            )
            assertEquals(listOf(null), library.days(), "undone: the read's date is outdated, so it stays hidden")
            library.revalidate()
            library.revalidate()
            advanceUntilIdle()
            assertEquals(listOf(ServerRedatedDay), library.days(), "the next read has the server's new date")
        }

    @Test
    fun aRemovedGameThatIsAddedBackHasNoDateUntilTheNextRead() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            assertEquals(emptyList<LocalDate?>(), library.days(), "removed: off the shelf")
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Playing),
                library.state.value.pager
                    ?.items
                    ?.single()
                    ?.standing,
            )
            assertEquals(listOf(null), library.days(), "added back: the server dated it again")
            library.revalidate()
            library.revalidate()
            advanceUntilIdle()
            assertEquals(listOf(ServerRedatedDay), library.days(), "the next read")
        }

    @Test
    fun aMoveAcrossTheWishlistThatTheServerRejectsStaysWithoutADateUntilTheNextRead() =
        test {
            backend.statuses[GAME] = "wishlist"
            val library = shelf(LibrarySection.Wishlist)
            assertEquals(listOf(ShelfDayAhead), library.days())
            rejectWrites()
            holdWrite()
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            assertEquals(emptyList<LocalDate?>(), library.days(), "the move is in flight: off the wishlist")
            answerHeldWrite()
            assertEquals(
                GameStanding.OnWishlist,
                library.state.value.pager
                    ?.items
                    ?.single()
                    ?.standing,
                "rejected and reverted",
            )
            assertEquals(listOf(null), library.days(), "hidden once, hidden until the next read")
            backend.intercept = { null }
            library.revalidate()
            library.revalidate()
            advanceUntilIdle()
            assertEquals(listOf(null), library.days(), "a rejected change confirmed nothing, so no background read")
            library.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(listOf(ShelfDayAhead), library.days(), "a read shows the server's date")
        }

    @Test
    fun aHiddenDateStaysHiddenWhenAStatusChangeInsideTheCollectionFollows() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            repository.setStatus(GAME, LibraryStatus.Completed)
            advanceUntilIdle()
            assertEquals(listOf(null), library.days())
        }

    @Test
    fun aRemovedGameHasNoDateInFlightAndAppliedAndTheNextReadDatesTheRowsAgain() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            backend.gates["DELETE v1/me/library/7"] = CompletableDeferred()
            repository.removeFromCollection(GAME)
            runCurrent()
            assertEquals(emptyList<LocalDate?>(), library.days(), "in flight: off the shelf")
            backend.gates.getValue("DELETE v1/me/library/7").complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<LocalDate?>(), library.days(), "applied")

            backend.statuses[OTHER_GAME] = "playing"
            backend.shelfAddedAt[OTHER_GAME] = LIST_ADDED_AT
            library.revalidate()
            library.revalidate()
            advanceUntilIdle()
            assertEquals(listOf(ListDay), library.days(), "the next read's dates")
        }

    @Test
    fun reloadingASortOrASearchTakesTheDatesOfTheNewRead() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            assertEquals(listOf(ShelfDayAhead), library.days())
            backend.shelfAddedAt[GAME] = "2026-03-01T12:00:00Z"
            library.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(listOf(LocalDate(2026, 3, 1)), library.days(), "a whole-second date has no fraction")
        }

    @Test
    fun theRowsOfAnEndedSessionAreGoneWithTheirDates() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            assertTrue(library.days().isNotEmpty())
            repository.sessionEnded()
            session.value = AuthState.SignedOut
            advanceUntilIdle()
            assertEquals(emptyList(), library.days())
        }

    @Test
    fun aListKeepsItsDateWhateverHappensToTheGamesLibraryEntry() =
        test {
            backend.statuses[GAME] = "playing"
            val list = listPage()
            holdWrite()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            assertEquals(listOf(ListDay), list.days(), "a move across, in flight")
            answerHeldWrite()
            assertEquals(listOf(ListDay), list.days(), "a move across, applied")
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()
            assertEquals(
                GameStanding.NotInLibrary,
                list.state.value.pager.items
                    .single()
                    .standing,
            )
            assertEquals(listOf(ListDay), list.days(), "removed")
        }

    @Test
    fun aGameRemovedFromTheListAndPutBackHasNoListDateUntilTheNextRead() =
        test {
            backend.statuses[GAME] = "playing"
            val list = listPage()
            repository.readGame(GAME)
            advanceUntilIdle()
            backend.gates["DELETE v1/me/lists/$LIST/games/7"] = CompletableDeferred()
            repository.setOnList(LIST, GAME, false)
            runCurrent()
            assertEquals(listOf(null), list.days(), "removal in flight")
            backend.gates.getValue("DELETE v1/me/lists/$LIST/games/7").complete(Unit)
            backend.gates.remove("DELETE v1/me/lists/$LIST/games/7")
            advanceUntilIdle()
            assertEquals(listOf(null), list.days(), "removal applied")
            repository.setOnList(LIST, GAME, true)
            advanceUntilIdle()
            assertEquals(listOf(null), list.days(), "put back: the server dated it again")
            list.revalidate()
            list.revalidate()
            advanceUntilIdle()
            assertEquals(listOf(ServerRedatedDay), list.days(), "the next read has the new list date")
        }

    @Test
    fun aListReadWhileTheGameIsBeingTakenOffTheListShowsNoDateAndKeepsNoneWhenItIsPutBack() =
        test {
            backend.statuses[GAME] = "playing"
            backend.lists[LIST] = mutableMapOf("name" to "Co-op", "description" to null)
            backend.members[LIST] = mutableSetOf(GAME)
            backend.listAddedAt[LIST to GAME] = LIST_ADDED_AT
            repository.refreshSummary()
            repository.readGame(GAME)
            advanceUntilIdle()
            backend.gates["DELETE v1/me/lists/$LIST/games/7"] = CompletableDeferred()
            repository.setOnList(LIST, GAME, false)
            runCurrent()

            // The page opens while the server still holds the game on the list, so the read returns it.
            val list = LibraryListViewModel(LIST, repository) { zone }
            list.load()
            runCurrent()
            assertEquals(1, list.state.value.pager.items.size, "the read still holds the game")
            assertEquals(listOf(null), list.days(), "its list date is being replaced")

            backend.gates.getValue("DELETE v1/me/lists/$LIST/games/7").complete(Unit)
            backend.gates.remove("DELETE v1/me/lists/$LIST/games/7")
            advanceUntilIdle()
            repository.setOnList(LIST, GAME, true)
            advanceUntilIdle()
            assertEquals(listOf(null), list.days(), "put back: the server dated it again")
            list.revalidate()
            list.revalidate()
            advanceUntilIdle()
            assertEquals(listOf(ServerRedatedDay), list.days(), "the next read has the new list date")
        }

    @Test
    fun aListRowKeepsItsDateWhenTheGamesRecordWasReadBeforeTheGameWasOnTheList() =
        test {
            backend.statuses[GAME] = "playing"
            repository.readGame(GAME)
            advanceUntilIdle()
            val list = listPage()
            assertEquals(listOf(ListDay), list.days(), "the record has no list yet, another device added it")
        }

    @Test
    fun anAddedDateThatIsNotADateIsAnUnreadableReadAndNeverAGuessedDay() =
        test {
            val badShelf =
                """{"items":[{"igdb_game_id":7,"status":"playing","added_at":"yesterday","version":1,"game":null}],""" +
                    """"total":1,"next_cursor":null}"""
            backend.intercept = { call -> Reply(HttpStatusCode.OK, badShelf).takeIf { call.path == "v1/me/library" } }
            assertEquals(
                LibraryRead.Failed(LibraryReadFailure.Unreadable),
                repository.shelf(ShelfRequest(wishlist = false, status = null, sort = LibrarySort.Added, null, null)),
            )
            val library = shelf()
            assertEquals(emptyList(), library.days(), "no row is shown with a made-up day")

            backend.lists[LIST] = mutableMapOf("name" to "Co-op", "description" to null)
            val badList =
                """{"list":{"id":"$LIST","name":"Co-op","description":null,"game_count":1,"deleted":false,""" +
                    """"version":1,"created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z"},""" +
                    """"items":[{"igdb_game_id":7,"added_at":"","library_status":null}],"total":1,"next_cursor":null}"""
            backend.intercept = { call ->
                Reply(HttpStatusCode.OK, badList).takeIf { call.path == "v1/me/lists/$LIST/games" }
            }
            assertEquals(
                LibraryRead.Failed(LibraryReadFailure.Unreadable),
                repository.listGames(ListRequest(LIST, LibrarySort.Added, null, null)),
            )
        }
}
