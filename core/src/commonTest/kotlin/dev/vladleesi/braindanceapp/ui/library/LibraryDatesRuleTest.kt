// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryBackend
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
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
import kotlin.test.assertNotEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val GAME = 7L
private const val OTHER_GAME = 8L
private const val LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val OTHER_LIST = "5c2a4b3f-1d6e-4f70-9b8c-0d1e2f3a4b5c"
private const val PATCH_GAME = "PATCH v1/me/library/7"
private const val LIST_ADDED_AT = "2026-11-02T08:00:00.500000Z"
private const val OTHER_LIST_ADDED_AT = "2026-10-05T08:00:00.500000Z"

// Another device's move: the server wrote this date, which is the 16th at UTC+1.
private const val MOVED_ADDED_AT = "2026-12-16T09:00:00.000000Z"
private val ShelfDay = LocalDate(2026, 12, 15)
private val ListDay = LocalDate(2026, 11, 2)
private val OtherListDay = LocalDate(2026, 10, 5)
private val MovedDay = LocalDate(2026, 12, 16)

// What the fake server writes for a row it dates again: 2026-12-17T00:00:0n.654321Z.
private val RedatedDay = LocalDate(2026, 12, 17)

/**
 * The one rule behind every date a page shows: a row shows the date its read gave only while no change that dates the
 * game again came after that read started, whatever order the reads and the writes arrive in. The tests step the
 * repository with held requests and look at every state in between, over a fake server that dates rows as the real
 * one does.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryDatesRuleTest : ViewModelTest() {
    private val backend = FakeLibraryBackend(dispatcher)
    private val session = MutableStateFlow<AuthState>(AuthState.SignedIn("ann"))
    private val scope = CoroutineScope(dispatcher + Job())
    private val time = TestTimeSource()
    private val repository =
        RemoteLibraryRepository(
            backend.remote,
            session,
            endSession = {},
            scope = scope,
            timeSource = time,
            analytics = noAnalytics,
        )
    private val zone = offset(1)

    private fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                backend.shelfAddedAt[GAME] = FakeLibraryBackend.SERVER_ADDED_AT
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

    private suspend fun TestScope.listPage(
        listId: String,
        addedAt: String,
    ): LibraryListViewModel {
        backend.lists[listId] = mutableMapOf("name" to "List $listId", "description" to null)
        backend.members.getOrPut(listId) { mutableSetOf() } += GAME
        backend.listAddedAt[listId to GAME] = addedAt
        repository.refreshSummary()
        val list = LibraryListViewModel(listId, repository) { zone }
        list.load()
        advanceUntilIdle()
        return list
    }

    private suspend fun knowTheGame() {
        repository.refreshSummary()
        repository.readGame(GAME)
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

    private fun undoLatest() = repository.undo(checkNotNull(repository.notice.value).id)

    // W1 to W3: the reviewer's probes, each ending with a reload that shows the server's new date.

    @Test
    fun aShelfReadWhileAMoveAndItsUndoAreInFlightHasNoDateAndTheReloadHasTheNewOne() =
        test {
            backend.statuses[GAME] = "playing"
            knowTheGame()
            advanceUntilIdle()
            holdWrite()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            undoLatest()
            runCurrent()

            // The shelf opens while the server still holds the game in the collection with its old date.
            val library = LibraryViewModel(LibrarySection.All, repository) { zone }
            library.load()
            runCurrent()
            assertEquals(listOf(null), library.days(), "the read came while the move and its undo were on their way")
            answerHeldWrite()
            assertNotEquals(FakeLibraryBackend.SERVER_ADDED_AT, backend.shelfAddedAt[GAME], "the server dated it again")
            assertEquals(listOf(null), library.days(), "both writes applied")

            library.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(listOf(RedatedDay), library.days(), "a reload has the server's new date")
        }

    @Test
    fun aListReadAnsweredBeforeARemovalAndPutBackAppliedHasNoDateAndTheReloadHasTheNewOne() =
        test {
            backend.statuses[GAME] = "playing"
            backend.lists[LIST] = mutableMapOf("name" to "Co-op", "description" to null)
            backend.members[LIST] = mutableSetOf(GAME)
            backend.listAddedAt[LIST to GAME] = LIST_ADDED_AT
            knowTheGame()
            advanceUntilIdle()
            val read = "GET v1/me/lists/$LIST/games"
            backend.answerGates[read] = CompletableDeferred()
            val list = LibraryListViewModel(LIST, repository) { zone }
            list.load()
            runCurrent()
            repository.setOnList(LIST, GAME, false)
            runCurrent()
            repository.setOnList(LIST, GAME, true)
            runCurrent()
            assertEquals(emptyList(), list.days(), "the answer to the read is still held")
            assertNotEquals(LIST_ADDED_AT, backend.listAddedAt[LIST to GAME], "the server dated the game again")

            backend.answerGates.getValue(read).complete(Unit)
            backend.answerGates.remove(read)
            advanceUntilIdle()
            assertEquals(listOf(null), list.days(), "the read's answer was produced before the removal and put-back")

            list.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(listOf(RedatedDay), list.days(), "a reload has the server's new date")
        }

    @Test
    fun aShelfReadAnsweredBeforeAMoveAndItsUndoAppliedHasNoDateAndTheReloadHasTheNewOne() =
        test {
            backend.statuses[GAME] = "playing"
            knowTheGame()
            advanceUntilIdle()
            val read = "GET v1/me/library"
            backend.answerGates[read] = CompletableDeferred()
            val library = LibraryViewModel(LibrarySection.All, repository) { zone }
            library.load()
            runCurrent()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            undoLatest()
            runCurrent()
            assertEquals(emptyList(), library.days(), "the answer to the read is still held")
            assertNotEquals(FakeLibraryBackend.SERVER_ADDED_AT, backend.shelfAddedAt[GAME], "dated again")

            backend.answerGates.getValue(read).complete(Unit)
            backend.answerGates.remove(read)
            advanceUntilIdle()
            assertEquals(listOf(null), library.days(), "the read's answer was produced before the move and the undo")

            library.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(listOf(RedatedDay), library.days(), "a reload has the server's new date")
        }

    // W5: a read that starts after the move was submitted and is answered before the server applied it.

    @Test
    fun aReadStartedAfterAMoveWasSubmittedHasNoDateWhileHeldAfterConfirmAndShowsTheNewOneAtTheNextRead() =
        test {
            backend.statuses[GAME] = "playing"
            knowTheGame()
            advanceUntilIdle()
            holdWrite()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            val library = LibraryViewModel(LibrarySection.All, repository) { zone }
            library.load()
            runCurrent()
            assertEquals(
                emptyList<LocalDate?>(),
                library.days(),
                "answered before the server applied the move, which takes it off",
            )
            answerHeldWrite()
            assertEquals(
                emptyList<LocalDate?>(),
                library.days(),
                "the move is confirmed and the server dated the game again",
            )

            val read =
                repository.shelf(ShelfRequest(wishlist = true, status = null, sort = LibrarySort.Added, null, null))
            val row = (read as LibraryRead.Value).value.items.single()
            assertEquals(
                true,
                row.readSequence >=
                    repository.memory.value.datesCurrentFrom
                        .entry(GAME),
                "a read after the move is current in the memory the screens see, with no other change to publish it",
            )
            assertEquals(listOf(RedatedDay), shelf(LibrarySection.Wishlist).days(), "a read after the move")
        }

    // W6: a move and its undo that reach the screen in one emission.

    @Test
    fun aMoveAndItsUndoInOneEmissionLeaveNoDateUntilTheNextRead() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            knowTheGame()
            assertEquals(listOf(ShelfDay), library.days())
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            undoLatest()
            runCurrent()
            assertEquals(listOf(null), library.days(), "the screen never saw the wishlist, and the date is gone")
            advanceUntilIdle()
            assertEquals(listOf(null), library.days(), "nothing is sent for it, and the date stays gone")

            library.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(listOf(ShelfDay), library.days(), "the next read has the server's date")
        }

    // W8 and W9: each date moves only with its own key.

    @Test
    fun aPutBackOnOneListHidesThatListsDateAndKeepsTheOtherListAndTheShelf() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            val list = listPage(LIST, LIST_ADDED_AT)
            val otherList = listPage(OTHER_LIST, OTHER_LIST_ADDED_AT)
            repository.readGame(GAME)
            advanceUntilIdle()
            assertEquals(listOf(ShelfDay), library.days())
            assertEquals(listOf(ListDay), list.days())
            assertEquals(listOf(OtherListDay), otherList.days())

            backend.gates["DELETE v1/me/lists/$LIST/games/7"] = CompletableDeferred()
            repository.setOnList(LIST, GAME, false)
            runCurrent()
            assertEquals(listOf(null), list.days(), "removal in flight")
            assertEquals(listOf(OtherListDay), otherList.days(), "in flight")
            backend.gates.getValue("DELETE v1/me/lists/$LIST/games/7").complete(Unit)
            backend.gates.remove("DELETE v1/me/lists/$LIST/games/7")
            advanceUntilIdle()
            repository.setOnList(LIST, GAME, true)
            advanceUntilIdle()
            assertEquals(listOf(null), list.days(), "put back")
            assertEquals(listOf(OtherListDay), otherList.days(), "the other list keeps its date")
            assertEquals(listOf(ShelfDay), library.days(), "the shelf keeps its date")

            list.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(listOf(RedatedDay), list.days(), "a reload has the new list date")
        }

    @Test
    fun aMoveAcrossHidesTheShelfDateAndKeepsTheDateOfEveryListTheGameIsOn() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            val list = listPage(LIST, LIST_ADDED_AT)
            knowTheGame()
            advanceUntilIdle()
            holdWrite()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            assertEquals(emptyList<LocalDate?>(), library.days(), "in flight: off All games")
            assertEquals(listOf(ListDay), list.days(), "in flight")
            answerHeldWrite()
            assertEquals(emptyList<LocalDate?>(), library.days(), "applied")
            assertEquals(listOf(ListDay), list.days(), "applied")
        }

    // W10 and W11: what another device did, learned by a read.

    @Test
    fun aGameAnotherDeviceMovedAcrossHidesTheOlderRowAndTheRevealingReadKeepsItsDates() =
        test {
            backend.statuses[GAME] = "playing"
            knowTheGame()
            val library = shelf()
            assertEquals(listOf(ShelfDay), library.days())

            backend.statuses[GAME] = "wishlist"
            backend.shelfAddedAt[GAME] = MOVED_ADDED_AT
            time += 61.seconds
            repository.readGame(GAME)
            advanceUntilIdle()
            assertEquals(
                emptyList<LocalDate?>(),
                library.days(),
                "no write of this repository came between: the read moved it off",
            )

            val wishlist = shelf(LibrarySection.Wishlist)
            assertEquals(listOf(MovedDay), wishlist.days(), "a read after it has the date")
            library.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(emptyList(), library.days(), "and the game is no longer in the collection")
        }

    @Test
    fun aPageReadThatShowsAnotherDevicesMoveKeepsItsOwnDatesAndHidesTheOlderPage() =
        test {
            backend.statuses[GAME] = "playing"
            knowTheGame()
            val library = shelf()

            backend.statuses[GAME] = "wishlist"
            backend.shelfAddedAt[GAME] = MOVED_ADDED_AT
            val wishlist = shelf(LibrarySection.Wishlist)
            assertEquals(listOf(MovedDay), wishlist.days(), "the revealing read keeps its dates")
            assertEquals(emptyList<LocalDate?>(), library.days(), "the older page has lost the row and its date")
        }

    @Test
    fun aGameAnotherDeviceTookOffAListHidesThatListsOlderRowAndAReloadHasTheNewDate() =
        test {
            backend.statuses[GAME] = "playing"
            val list = listPage(LIST, LIST_ADDED_AT)
            time += 61.seconds
            repository.readGame(GAME)
            advanceUntilIdle()
            assertEquals(listOf(ListDay), list.days())

            backend.members.getValue(LIST).remove(GAME)
            backend.listAddedAt.remove(LIST to GAME)
            time += 61.seconds
            repository.readGame(GAME)
            advanceUntilIdle()
            assertEquals(listOf(null), list.days(), "another device changed the membership")

            backend.members.getValue(LIST).add(GAME)
            backend.listAddedAt[LIST to GAME] = MOVED_ADDED_AT
            list.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(listOf(MovedDay), list.days(), "a reload has the date the server wrote")
        }

    // W12: a game that load more repeats.

    @Test
    fun aGameHiddenOnTheFirstPageStaysHiddenWhenLoadMoreRepeatsItAndAReloadShowsTheDates() =
        test {
            backend.statuses[GAME] = "playing"
            knowTheGame()

            fun row(
                id: Long,
                addedAt: String,
            ) = """{"igdb_game_id":$id,"status":"playing","added_at":"$addedAt","version":1,""" +
                """"game":{"name":"Game $id","adult":false}}"""

            backend.intercept = { call ->
                val isNotAShelfRead = call.path != "v1/me/library" || call.method != "GET"
                if (isNotAShelfRead) {
                    null
                } else if ("cursor=" in call.query) {
                    val rows = row(GAME, MOVED_ADDED_AT) + "," + row(OTHER_GAME, OTHER_LIST_ADDED_AT)
                    Reply(HttpStatusCode.OK, """{"items":[$rows],"total":2,"next_cursor":null}""")
                } else {
                    val rows = row(GAME, FakeLibraryBackend.SERVER_ADDED_AT)
                    Reply(HttpStatusCode.OK, """{"items":[$rows],"total":2,"next_cursor":"c1"}""")
                }
            }
            val library = shelf()
            assertEquals(listOf(ShelfDay), library.days())
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(listOf(null), library.days())

            library.loadMore()
            advanceUntilIdle()
            assertEquals(listOf(null, OtherListDay), library.days(), "the first page's row stays and stays hidden")

            library.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(listOf(ShelfDay), library.days(), "a reload shows the dates of its read")
        }
}
