// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryBackend
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.ui.account.offset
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
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val GAME = 7L
private const val LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val OTHER_LIST = "5c2a4b3f-1d6e-4f70-9b8c-0d1e2f3a4b5c"
private const val LIST_ADDED_AT = "2026-11-02T08:00:00.500000Z"

// Another device's move: the server wrote this date, which is the 16th at UTC+1.
private const val MOVED_ADDED_AT = "2026-12-16T09:00:00.000000Z"
private val ShelfDay = LocalDate(2026, 12, 15)
private val ListDay = LocalDate(2026, 11, 2)
private val MovedDay = LocalDate(2026, 12, 16)

/**
 * A change another device made is found by a read of this repository, which holds most games it shows only as page
 * rows. A row read before the change must lose its date whichever read finds the change: the first read of the game
 * (opening its page or its picker), another page that shows the game elsewhere, or the check after a lost answer.
 * A read that finds nothing changed must hide nothing.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryDatesLearnedTest : ViewModelTest() {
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

    private suspend fun TestScope.listPage(listId: String): LibraryListViewModel {
        backend.lists[listId] = mutableMapOf("name" to "List $listId", "description" to null)
        backend.members.getOrPut(listId) { mutableSetOf() } += GAME
        backend.listAddedAt[listId to GAME] = LIST_ADDED_AT
        repository.refreshSummary()
        val list = LibraryListViewModel(listId, repository) { zone }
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

    private fun moveAcrossOnAnotherDevice() {
        backend.statuses[GAME] = "wishlist"
        backend.shelfAddedAt[GAME] = MOVED_ADDED_AT
    }

    // R4-1 A, B and C, with no earlier read of the game.

    @Test
    fun aGameNotHeldThatAnotherDeviceMovedAcrossLosesTheOlderRowsDateAtItsFirstReadAndTheNewPageKeepsItsOwn() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            assertEquals(listOf(ShelfDay), library.days())

            moveAcrossOnAnotherDevice()
            repository.readGame(GAME)
            advanceUntilIdle()
            assertEquals(
                emptyList<LocalDate?>(),
                library.days(),
                "the memory knows of the move, so the row and the date the server replaced leave All games",
            )

            assertEquals(listOf(MovedDay), shelf(LibrarySection.Wishlist).days(), "a page read after it has the date")
        }

    @Test
    fun aGameNotHeldThatAnotherDeviceTookOffAListLosesTheOlderRowsDateAtItsFirstReadAndAReloadHasTheNewOne() =
        test {
            backend.statuses[GAME] = "playing"
            val list = listPage(LIST)
            assertEquals(listOf(ListDay), list.days())

            backend.members.getValue(LIST).remove(GAME)
            backend.listAddedAt.remove(LIST to GAME)
            repository.readGame(GAME)
            advanceUntilIdle()
            assertEquals(listOf(null), list.days(), "the game is off the list as the memory knows")

            backend.members.getValue(LIST).add(GAME)
            backend.listAddedAt[LIST to GAME] = MOVED_ADDED_AT
            list.setSort(LibrarySort.Name)
            advanceUntilIdle()
            assertEquals(listOf(MovedDay), list.days())
        }

    @Test
    fun aGameNotHeldThatAnotherPageShowsOnTheOtherSideLosesTheOlderRowsDateAndTheNewPageKeepsItsOwn() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            moveAcrossOnAnotherDevice()

            val wishlist = shelf(LibrarySection.Wishlist)

            assertEquals(listOf(MovedDay), wishlist.days(), "the revealing read keeps its dates")
            assertEquals(listOf(null), library.days(), "the older page shows the game on the other side")
        }

    @Test
    fun aListPageThatShowsAGameOnTheOtherSideHidesTheShelfRowToo() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            moveAcrossOnAnotherDevice()

            val list = listPage(LIST)

            assertEquals(listOf(ListDay), list.days())
            assertEquals(listOf(null), library.days(), "its library standing on the list page is the new side")
        }

    // The first read of a game that nothing changed hides nothing: the most common way to learn a game.

    @Test
    fun openingAGameThatNothingChangedKeepsEveryDateOfThePagesReadBeforeAndAfterAMinute() =
        test {
            backend.statuses[GAME] = "playing"
            val library = shelf()
            val list = listPage(LIST)
            repository.readGame(GAME)
            time += 61.seconds
            repository.readGame(GAME)
            shelf(LibrarySection.Wishlist)
            library.revalidate()
            list.revalidate()
            advanceUntilIdle()

            assertEquals(listOf(ShelfDay), library.days())
            assertEquals(listOf(ListDay), list.days())
        }

    // The check after a lost answer adopts the server's record: it finds the change too.

    @Test
    fun aLostAnswerWhoseCheckFindsAnotherDevicesMoveHidesTheOlderRowsDate() =
        test {
            backend.statuses[GAME] = "playing"
            repository.refreshSummary()
            repository.readGame(GAME)
            val library = shelf()
            assertEquals(listOf(ShelfDay), library.days())

            moveAcrossOnAnotherDevice()
            // Every try is lost, so the repository asks the server where the game stands.
            backend.intercept = { call -> if (call.method == "PATCH") throw FakeLibraryBackend.LostAnswer() else null }
            repository.setStatus(GAME, LibraryStatus.Completed)
            advanceUntilIdle()

            assertEquals(
                emptyList<LocalDate?>(),
                library.days(),
                "the check found the move to the wishlist, so the row left All games",
            )
            assertEquals(listOf(MovedDay), shelf(LibrarySection.Wishlist).days())
        }

    @Test
    fun aLostAnswerWhoseCheckFindsAnotherDevicesRemovalFromAListHidesThatListsOlderRowsDate() =
        test {
            backend.statuses[GAME] = "playing"
            val list = listPage(LIST)
            backend.lists[OTHER_LIST] = mutableMapOf("name" to "Other", "description" to null)
            repository.refreshSummary()
            repository.readGame(GAME)
            assertEquals(listOf(ListDay), list.days())

            backend.members.getValue(LIST).remove(GAME)
            backend.listAddedAt.remove(LIST to GAME)
            backend.intercept = { call -> if (call.method == "POST") throw FakeLibraryBackend.LostAnswer() else null }
            repository.setOnList(OTHER_LIST, GAME, true)
            advanceUntilIdle()

            assertEquals(listOf(null), list.days(), "a change on another list, and the check found the removal")
        }

    // Review 5: what pages showed belongs to one account, and a page still on its way shows nothing yet.

    @Test
    fun anAccountSwitchForgetsWhatTheOldAccountsPagesShowedSoTheNewAccountsFirstReadHidesNothing() =
        test {
            backend.statuses[GAME] = "playing"
            shelf()
            backend.statuses[GAME] = "wishlist"
            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()
            // The new account's page is still on its way when its first read of the game answers, so only what the
            // old account's page showed could make that read look like a move.
            val read = "GET v1/me/library"
            backend.answerGates[read] = CompletableDeferred()
            val wishlist = LibraryViewModel(LibrarySection.Wishlist, repository) { zone }
            wishlist.load()
            runCurrent()

            repository.readGame(GAME)
            runCurrent()
            backend.answerGates.getValue(read).complete(Unit)
            backend.answerGates.remove(read)
            advanceUntilIdle()

            assertEquals(listOf(ShelfDay), wishlist.days(), "the old account's collection row is not compared")
        }

    @Test
    fun aPageStillOnItsWayDuringTheFirstReadOfAGameNoPageHasShownKeepsItsDate() =
        test {
            backend.statuses[GAME] = "playing"
            val read = "GET v1/me/library"
            backend.answerGates[read] = CompletableDeferred()
            val library = LibraryViewModel(LibrarySection.All, repository) { zone }
            library.load()
            runCurrent()

            repository.readGame(GAME)
            runCurrent()
            backend.answerGates.getValue(read).complete(Unit)
            backend.answerGates.remove(read)
            advanceUntilIdle()

            assertEquals(listOf(ShelfDay), library.days(), "nothing changed, so the page's date stands")
        }
}
