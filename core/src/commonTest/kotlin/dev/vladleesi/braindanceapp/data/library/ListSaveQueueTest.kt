// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals

/** A save that waits in its list's queue checks, before every request, that nothing it was made for has ended. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ListSaveQueueTest : ListSaveFixture() {
    /** A first save that holds the list's read, and a second behind it. The log starts empty after both ran. */
    private fun TestScope.queued(second: ListDraft): CompletableDeferred<Unit> {
        val held = CompletableDeferred<Unit>()
        backend.gates["GET v1/me/lists"] = held
        repository.saveList(listId, shown(), ListDraft(name = "First")) { outcomes += it }
        runCurrent()
        repository.saveList(listId, shown(), second) { outcomes += it }
        runCurrent()
        backend.seen.clear()
        return held
    }

    private fun TestScope.release(held: CompletableDeferred<Unit>) {
        backend.gates.clear()
        held.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun aQueuedSaveSendsNothingAfterASignOut() =
        test {
            openedList(isPublic = true)
            val held = queued(ListDraft(isPublic = false))
            session.value = AuthState.SignedOut
            runCurrent()
            release(held)

            assertEquals(emptyList(), log())
            assertEquals(emptyList(), told())
        }

    @Test
    fun aQueuedSaveSendsNothingAfterAnotherAccountSignedIn() =
        test {
            openedList(isPublic = true)
            val held = queued(ListDraft(isPublic = false))
            session.value = AuthState.SignedIn("bob")
            runCurrent()
            release(held)

            assertEquals(emptyList(), log())
        }

    @Test
    fun aQueuedSaveSendsNothingWhenTheSameAccountSignsInAgain() =
        test {
            openedList(isPublic = true)
            val held = queued(ListDraft(isPublic = false))
            session.value = AuthState.SignedOut
            runCurrent()
            session.value = AuthState.SignedIn("ann")
            runCurrent()
            release(held)

            assertEquals(true, serverPublic(), "the ended session's save changes nothing")
            assertEquals(emptyList(), log().filter { it.startsWith("PATCH") })
            assertEquals(emptyList(), told(), "and tells a form that is closed nothing")
        }

    @Test
    fun aQueuedSaveSendsNothingAfterTheListWasDeletedAndIsToldNothing() =
        test {
            openedList(isPublic = true)
            val held = queued(ListDraft(isPublic = false))
            repository.deleteList(listId)
            runCurrent()
            release(held)

            assertEquals(listOf("DELETE"), log())
            assertEquals(emptyList(), told(), "the player's own delete ends a save without a word")
        }

    @Test
    fun aWaitingSaveOfAListThatTurnedOutGoneIsToldGone() =
        test {
            openedList()
            val held = queued(ListDraft(name = "Second"))
            backend.lists.remove(listId)
            release(held)

            assertEquals(listOf("Gone", "Gone"), told())
        }

    @Test
    fun aSaveRunningWhenAMemberChangeFindsTheListGoneIsToldGone() =
        test {
            openedList()
            known()
            val held = CompletableDeferred<Unit>()
            backend.gates["GET v1/me/lists"] = held
            repository.saveList(listId, shown(), ListDraft(name = "Mine")) { outcomes += it }
            runCurrent()
            backend.lists.remove(listId)
            repository.setOnList(listId, GAME, true)
            advanceUntilIdle()
            release(held)

            assertEquals(listOf("Gone"), told())
        }

    @Test
    fun aDeleteDuringALostCreateEndsAWaitingSaveWithoutAWord() =
        test {
            repository.refreshSummary()
            val held = CompletableDeferred<Unit>()
            backend.gates["POST"] = held
            val id = repository.createList("Co-op", null)
            runCurrent()
            repository.saveList(id, shown(id), ListDraft(name = "Second")) { outcomes += it }
            runCurrent()
            repository.deleteList(id)
            backend.intercept = { call -> if (call.method == "POST") throw FakeLibraryBackend.LostAnswer() else null }
            release(held)

            assertEquals(emptyList(), told())
        }

    @Test
    fun twoListsAreSavedAtTheSameTimeWithoutWaitingForEachOther() =
        test {
            val other = "00000000-0000-4000-8000-0000000000bb"
            listOnServer("Other", id = other)
            openedList()
            val held = CompletableDeferred<Unit>()
            backend.gates["PATCH v1/me/lists/$listId"] = held
            repository.saveList(listId, shown(), ListDraft(name = "One", isPublic = true)) { outcomes += it }
            repository.saveList(other, shown(other), ListDraft(name = "Two")) { outcomes += it }
            runCurrent()

            assertEquals(listOf("Saved"), told())
            assertEquals("Two", shownName(other))
            assertEquals(false, isShownPublic(other))
            release(held)
            assertEquals("One", shownName())
        }

    @Test
    fun aCreateThatFailedForGoodLeavesNoListEvenWhenItsDeleteFailsToo() =
        test {
            repository.refreshSummary()
            val held = CompletableDeferred<Unit>()
            backend.gates["POST"] = held
            val id = repository.createList("Co-op", null)
            runCurrent()
            repository.deleteList(id)
            backend.intercept = { call ->
                when (call.method) {
                    "POST" -> FakeLibraryBackend.error(HttpStatusCode.Conflict, "list_limit_reached")
                    "DELETE" -> FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate_limited")
                    else -> null
                }
            }
            release(held)
            backend.intercept = { null }
            repository.refreshSummary()

            assertEquals(null, shownName(id))
        }

    @Test
    fun aListMadeAndDeletedWhileOfflineDoesNotComeBackWhenTheDeleteFailsToo() =
        test {
            repository.refreshSummary()
            backend.intercept = { call -> if (call.method != "GET") throw FakeLibraryBackend.LostAnswer() else null }
            val id = repository.createList("Co-op", null)
            runCurrent()
            repository.deleteList(id)
            advanceUntilIdle()
            backend.intercept = { null }
            repository.refreshSummary()
            advanceUntilIdle()

            assertEquals(null, shownName(id), "the server never had it")
        }

    @Test
    fun aListThatTheServerHasIsShownAgainWhenItsCreateAnswerWasLostAndItsDeleteWasRefused() =
        test {
            repository.refreshSummary()
            backend.loseAnswerOnce += "POST v1/me/lists"
            var attempts = 0
            backend.intercept = { call ->
                when {
                    call.method == "POST" && ++attempts > 1 -> throw FakeLibraryBackend.LostAnswer()
                    call.method == "DELETE" -> FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate_limited")
                    else -> null
                }
            }
            val id = repository.createList("Co-op", null)
            runCurrent()
            repository.deleteList(id)
            advanceUntilIdle()
            backend.intercept = { null }
            repository.refreshSummary()
            advanceUntilIdle()

            assertEquals("Co-op", shownName(id), "the server has it, so the next overview shows it")
        }

    @Test
    fun aLate401OfASaveOfTheSessionBeforeDoesNotEndTheSameAccountsNewSession() =
        test {
            openedList()
            val held = CompletableDeferred<Unit>()
            backend.gates["GET v1/me/lists"] = held
            backend.intercept = { call ->
                if (isListRead(call)) FakeLibraryBackend.error(HttpStatusCode.Unauthorized, "unauthorized") else null
            }
            repository.saveList(listId, shown(), ListDraft(name = "Mine")) { outcomes += it }
            runCurrent()
            session.value = AuthState.SignedOut
            runCurrent()
            session.value = AuthState.SignedIn("ann")
            runCurrent()
            repository.refreshSummary()
            release(held)

            assertEquals(0, sessionEndedCalls)
            assertEquals(emptyList(), told())
        }

    private companion object {
        const val GAME = 7L
    }
}
