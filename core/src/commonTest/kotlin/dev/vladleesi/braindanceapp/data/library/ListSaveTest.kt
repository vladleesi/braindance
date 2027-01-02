// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Saving a list's name and description: the form reads first, sends only what it touched, and never overwrites. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ListSaveTest : ListSaveFixture() {
    private val renamed = """PATCH {"name":"Renamed"} if-match "1""""

    @Test
    fun aRenameReadsTheListThenSendsTheNameAloneWithTheVersionRead() =
        test {
            openedList()
            save(ListDraft(name = "Renamed"))

            assertEquals(listOf("Saved"), told())
            assertEquals(listOf("GET list", renamed), log())
            assertEquals("Renamed", shownName())
        }

    @Test
    fun aClearedDescriptionIsSentAsNullAndNothingElseGoesWithIt() =
        test {
            openedList(description = "Notes")
            save(ListDraft(description = ""))

            assertEquals(listOf("Saved"), told())
            assertEquals(listOf("GET list", """PATCH {"description":null} if-match "1""""), log())
            assertNull(backend.lists.getValue(listId)["description"])
        }

    @Test
    fun aFormThatTouchedNothingSendsNothingAndTextWithCrLfIsLeftAlone() =
        test {
            openedList(description = "one\r\ntwo")
            save(ListDraft())

            assertEquals(listOf("Saved"), told())
            assertEquals(emptyList(), log())
        }

    @Test
    fun aNameThatAnotherDeviceChangedIsShownAndNothingIsSent() =
        test {
            openedList()
            backend.listChangedElsewhere(listId, name = "Theirs")
            save(ListDraft(name = "Mine"))

            assertEquals(listOf(changed("Theirs")), told())
            assertEquals(listOf("GET list"), log())
            assertEquals("Theirs", backend.lists.getValue(listId)["name"])
        }

    @Test
    fun aDescriptionThatAnotherDeviceChangedStopsARenameToo() =
        test {
            openedList()
            backend.listChangedElsewhere(listId, description = "Theirs")
            save(ListDraft(name = "Mine"))

            assertEquals(listOf(changed("Co-op", "Theirs")), told())
            assertEquals(listOf("GET list"), log())
        }

    @Test
    fun aChangeBetweenTheReadAndTheWriteIsReadOnceAndThenReported() =
        test {
            openedList()
            var fired = false
            backend.intercept = { call ->
                if (isListWrite(call) && !fired) backend.listChangedElsewhere(listId, name = "Theirs")
                fired = fired || isListWrite(call)
                null
            }
            save(ListDraft(name = "Mine"))

            assertEquals(listOf(changed("Theirs")), told())
            assertEquals(listOf("GET list", """PATCH {"name":"Mine"} if-match "1"""", "GET list"), log())
        }

    @Test
    fun aRetryOfTheClientThatMeetsItsOwnWriteIsSavedAfterOneRead() =
        test {
            openedList()
            backend.loseAnswerOnce += "PATCH"
            save(ListDraft(name = "Renamed"))

            assertEquals(listOf("Saved"), told())
            assertEquals(listOf("GET list", renamed, renamed, "GET list"), log())
            assertEquals("Renamed", backend.lists.getValue(listId)["name"])
        }

    @Test
    fun aReadThatFailsAfterAConflictLeavesItOpen() =
        test {
            openedList()
            var reads = 0
            backend.intercept = { call ->
                if (isListWrite(call)) backend.listChangedElsewhere(listId, name = "Theirs")
                if (isListRead(call) && ++reads > 1) throw FakeLibraryBackend.LostAnswer() else null
            }
            save(ListDraft(name = "Mine"))

            assertEquals(listOf("Unknown"), told())
        }

    @Test
    fun aListThatIsNotThereOrIsDeletedIsGoneAndLeavesThePage() =
        test {
            openedList()
            backend.intercept = { call ->
                if (isListRead(call)) FakeLibraryBackend.error(HttpStatusCode.NotFound, "list_not_found") else null
            }
            save(ListDraft(name = "Mine"))
            assertEquals(listOf("Gone"), told())
            assertNull(
                repository.memory.value.summary
                    ?.lists
                    ?.firstOrNull { it.id == listId },
            )

            backend.intercept = { null }
            openedList()
            outcomes.clear()
            backend.intercept = { call -> if (isListRead(call)) tombstone() else null }
            save(ListDraft(name = "Mine"))
            assertEquals(listOf("Gone"), told())
        }

    @Test
    fun aRefusedSessionEndsItAndTellsTheFormNothing() =
        test {
            openedList()
            backend.intercept = { call ->
                if (isListWrite(call)) FakeLibraryBackend.error(HttpStatusCode.Unauthorized, "unauthorized") else null
            }
            save(ListDraft(name = "Mine"))

            assertEquals(1, sessionEndedCalls)
            assertEquals(emptyList(), told())
        }

    @Test
    fun aNameTheLibraryRefusesSendsNothingAndTheServersRefusalIsTheSameAnswer() =
        test {
            openedList()
            save(ListDraft(name = "   "))
            assertEquals(listOf("Rejected name"), told())
            assertEquals(emptyList(), log())

            outcomes.clear()
            save(ListDraft(description = "x".repeat(301)))
            assertEquals(listOf("Rejected description"), told())
            assertEquals(emptyList(), log())

            outcomes.clear()
            backend.intercept = { call ->
                if (isListWrite(call)) FakeLibraryBackend.error(HttpStatusCode.BadRequest, "invalid_name") else null
            }
            save(ListDraft(name = "Mine"))
            assertEquals(listOf("Rejected name"), told())
        }

    @Test
    fun aRefusalIsToldApartFromALostAnswerAndTheNameStaysAsItWas() =
        test {
            openedList()
            backend.intercept = { call ->
                if (isListWrite(
                        call,
                    )
                ) {
                    FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate_limited")
                } else {
                    null
                }
            }
            save(ListDraft(name = "Mine"))
            backend.intercept = { call ->
                if (isListWrite(
                        call,
                    )
                ) {
                    FakeLibraryBackend.error(HttpStatusCode.ServiceUnavailable, "library_busy")
                } else {
                    null
                }
            }
            save(ListDraft(name = "Mine"))
            backend.intercept = losing("""PATCH {"name":"Mine"} if-match "1"""")
            save(ListDraft(name = "Mine"))

            assertEquals(listOf("Refused too many", "Refused", "Unknown"), told())
            assertEquals("Co-op", shownName())
        }

    @Test
    fun aSaveForAListThatIsStillBeingMadeWaitsForItThenReads() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            backend.seen.clear()
            save(ListDraft(name = "Renamed"), id = id)

            assertEquals(listOf("Saved"), told())
            assertEquals(listOf("POST", "GET list", """PATCH {"name":"Renamed"} if-match "1""""), log())
        }

    @Test
    fun aListThePageDoesNotHoldIsGone() =
        test {
            repository.refreshSummary()
            save(ListDraft(name = "Mine"), saved = ListHeader(listId, "Co-op", null, 0, false))

            assertEquals(listOf("Gone"), told())
            assertTrue(log().none { it.startsWith("PATCH") })
        }

    @Test
    fun aLateAnswerNeverBringsBackADeletedListAndTheDeleteIsSent() =
        test {
            openedList()
            val held = CompletableDeferred<Unit>()
            backend.answerGates["PATCH"] = held
            repository.saveList(listId, shown(), ListDraft(name = "Renamed")) { outcomes += it }
            runCurrent()
            repository.deleteList(listId)
            held.complete(Unit)
            advanceUntilIdle()

            assertEquals(emptyList(), told())
            assertNull(
                repository.memory.value.summary
                    ?.lists
                    ?.firstOrNull { it.id == listId },
            )
            assertTrue("DELETE" in log())
            assertNull(backend.lists[listId])
        }

    @Test
    fun anOverviewAskedBeforeTheAnswerAndArrivingAfterItDoesNotReplaceIt() =
        test {
            openedList()
            val held = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = held
            val read = async { repository.refreshSummary() }
            runCurrent()
            save(ListDraft(name = "Renamed"))
            assertEquals("Renamed", shownName())

            backend.answerGates.clear()
            held.complete(Unit)
            read.await()
            advanceUntilIdle()

            assertEquals("Renamed", shownName())
        }

    @Test
    fun aListMadeWhileSignedInIsStillThereForAnotherAccountToNeverSee() =
        test {
            openedList()
            val held = CompletableDeferred<Unit>()
            backend.gates["GET"] = held
            repository.saveList(listId, shown(), ListDraft(name = "Renamed")) { outcomes += it }
            runCurrent()
            session.value = AuthState.SignedIn("bob")
            backend.gates.clear()
            held.complete(Unit)
            advanceUntilIdle()

            assertEquals(emptyList(), told())
            assertTrue(log().none { it.startsWith("PATCH") })
        }
}
