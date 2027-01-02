// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryBackend
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val GAME = 7L
private const val GAME_READ = "GET v1/me/games/7"

/**
 * The picker opens ready from where the screen showed the game: its statuses work at once, and only the ticks of the
 * lists wait for the game to be read (owner, 2026-12-20: "performance first").
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CollectionPickerReadyTest : ViewModelTest() {
    private val backend = FakeLibraryBackend(dispatcher)
    private val session = MutableStateFlow<AuthState>(AuthState.Unknown)
    private val scope = CoroutineScope(dispatcher + Job())
    private val repository =
        RemoteLibraryRepository(backend.remote, session, endSession = {}, scope = scope, analytics = noAnalytics)

    private fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                session.value = AuthState.SignedIn("ann")
                block()
            } finally {
                repository.close()
                scope.coroutineContext[Job]?.cancel()
            }
        }

    /** A list named [name] that holds the game, made on the server, with the overview read to know it. */
    private suspend fun TestScope.listHoldingTheGame(name: String): String {
        repository.refreshSummary()
        val id = repository.createList(name, null)
        advanceUntilIdle()
        backend.members.getOrPut(id) { mutableSetOf() } += GAME
        return id
    }

    @Test
    fun opensReadyFromTheShownStandingInTheSameCallBeforeAnyAnswer() =
        test {
            val playing = GameStanding.InCollection(LibraryStatus.Playing)
            val picker = CollectionPickerViewModel(repository)
            picker.open(GAME, playing)
            // No coroutine has run yet: the state was set by open itself.
            val open = assertIs<PickerState.Open>(picker.state.value)
            assertEquals(playing, open.standing)
            assertFalse(open.listsKnown, "the lists' ticks are not read yet")
            assertFalse(open.listsFailed)
            advanceUntilIdle()
            assertTrue(assertIs<PickerState.Open>(picker.state.value).listsKnown)
        }

    @Test
    fun waitsWithoutAShownStandingAndNeverShowsClosedOnceOpened() =
        test {
            val picker = CollectionPickerViewModel(repository)
            picker.open(GAME)
            assertIs<PickerState.Loading>(picker.state.value)
            val seen = mutableListOf<PickerState>()
            val watching =
                backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { picker.state.collect { seen += it } }
            advanceUntilIdle()
            watching.cancel()
            assertTrue(seen.none { it is PickerState.Closed }, "an update on its way never closes it again: $seen")
            assertEquals(GameStanding.NotInLibrary, assertIs<PickerState.Open>(picker.state.value).standing)
        }

    @Test
    fun ticksTheListsOnlyOnceTheGameIsReadAndIgnoresATickBefore() =
        test {
            listHoldingTheGame("Co-op nights")
            val favorites = repository.createList("Favorites", null)
            advanceUntilIdle()
            val gate = CompletableDeferred<Unit>()
            backend.gates[GAME_READ] = gate
            val picker = CollectionPickerViewModel(repository)
            picker.open(GAME, GameStanding.InCollection(LibraryStatus.Completed))
            runCurrent()
            val waiting = assertIs<PickerState.Open>(picker.state.value)
            assertEquals(
                listOf("Co-op nights", "Favorites"),
                waiting.lists.map { it.list.name },
                "the names keep their rows",
            )
            assertTrue(waiting.lists.none { it.ticked })
            // A tick now would be read against boxes that show nothing yet.
            picker.toggleList(favorites)
            gate.complete(Unit)
            advanceUntilIdle()
            val read = assertIs<PickerState.Open>(picker.state.value)
            assertTrue(read.listsKnown)
            assertEquals(listOf(true, false), read.lists.map { it.ticked })
            assertTrue(GAME !in backend.members[favorites].orEmpty(), "the tick before the read did nothing")
        }

    @Test
    fun takesAStatusWhileTheGameIsReadAndSavesItOnceTheReadHasAnswered() =
        test {
            val gate = CompletableDeferred<Unit>()
            backend.gates[GAME_READ] = gate
            val picker = CollectionPickerViewModel(repository)
            picker.open(GAME, GameStanding.NotInLibrary)
            runCurrent()
            picker.pickStatus(LibraryStatus.Backlog)
            runCurrent()
            assertIs<PickerState.Open>(picker.state.value, "it stays ready")
            // The repository needs where the game stands for the notice and its Undo, so it saves after the read.
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals("backlog", backend.statuses[GAME])
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Backlog),
                assertIs<PickerState.Open>(picker.state.value).standing,
            )
        }

    @Test
    fun aGameAnotherScreenHasReadOpensWithItsTicksAtOnce() =
        test {
            val coop = listHoldingTheGame("Co-op nights")
            // Another picker, as on the game's page, read the game and saved a status.
            val other = CollectionPickerViewModel(repository)
            other.open(GAME, GameStanding.NotInLibrary)
            advanceUntilIdle()
            other.pickStatus(LibraryStatus.Playing)
            other.close()
            advanceUntilIdle()
            val picker = CollectionPickerViewModel(repository)
            picker.open(GAME, GameStanding.InCollection(LibraryStatus.Playing))
            val open = assertIs<PickerState.Open>(picker.state.value)
            assertTrue(open.listsKnown && open.lists.single { it.list.id == coop }.ticked, "in the first frame")
        }

    @Test
    fun takesTheGameOffTheListItWasShownOnWithoutWaitingForTheLists() =
        test {
            val coop = listHoldingTheGame("Co-op nights")
            val gate = CompletableDeferred<Unit>()
            backend.gates[GAME_READ] = gate
            val picker = CollectionPickerViewModel(repository)
            picker.open(GAME, GameStanding.InCollection(LibraryStatus.Playing))
            runCurrent()
            assertFalse(assertIs<PickerState.Open>(picker.state.value).listsKnown)
            picker.removeFromList(coop)
            gate.complete(Unit)
            advanceUntilIdle()
            assertFalse(assertIs<PickerState.Open>(picker.state.value).lists.single().ticked)
            assertEquals(emptySet(), backend.members[coop].orEmpty())
        }

    @Test
    fun saysTheListsFailedWhileTheStatusesStayReady() =
        test {
            backend.intercept = { call ->
                if (call.toString() == GAME_READ) {
                    FakeLibraryBackend.error(HttpStatusCode.ServiceUnavailable, "x")
                } else {
                    null
                }
            }
            val picker = CollectionPickerViewModel(repository)
            picker.open(GAME, GameStanding.OnWishlist)
            advanceUntilIdle()
            val open = assertIs<PickerState.Open>(picker.state.value)
            assertTrue(open.listsFailed && !open.listsKnown)
            assertEquals(GameStanding.OnWishlist, open.standing)
            backend.intercept = { null }
            picker.retry()
            advanceUntilIdle()
            val again = assertIs<PickerState.Open>(picker.state.value)
            assertTrue(again.listsKnown && !again.listsFailed)
        }

    @Test
    fun prefetchReadsTheGameSoTheOpenedPickerHasItsListsAtOnce() =
        test {
            val picker = CollectionPickerViewModel(repository)
            picker.prefetch(GAME)
            advanceUntilIdle()
            assertEquals(1, backend.requestsLike(GAME_READ).size)
            picker.open(GAME, GameStanding.NotInLibrary)
            assertTrue(
                assertIs<PickerState.Open>(picker.state.value).listsKnown,
                "ready with its ticks in the first frame",
            )
            advanceUntilIdle()
            assertEquals(1, backend.requestsLike(GAME_READ).size, "the open reads nothing again")
        }

    @Test
    fun prefetchReadsNothingForAGuest() =
        test {
            session.value = AuthState.SignedOut
            advanceUntilIdle()
            val before = backend.seen.size
            CollectionPickerViewModel(repository).prefetch(GAME)
            advanceUntilIdle()
            assertEquals(before, backend.seen.size)
            assertNull(repository.memory.value.games[GAME])
        }
}
