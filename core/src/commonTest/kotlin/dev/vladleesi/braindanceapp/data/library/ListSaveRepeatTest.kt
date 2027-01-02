// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/**
 * What the page shows of a publish that has no answer, and the one repeat of the private choice that follows it. The
 * page shows what the server may hold. A save that must still go out is a separate matter from what the page shows.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ListSaveRepeatTest : ListSaveFixture() {
    private val publish = """PATCH {"public":true} if-match "1""""
    private val unpublish = """PATCH {"public":false}"""

    /** A publish that no answer comes back for, whatever the server did with it. */
    private fun losePublish() {
        backend.intercept = losing(publish)
    }

    @Test
    fun anOverviewAnsweredWhileAPublishIsInFlightSettlesNothingEvenWhenTheAnswerIsLost() =
        test {
            openedList()
            val held = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = held
            var landed = false
            backend.intercept = { call ->
                if (isListWrite(call)) {
                    // The request lands on the server only now, after the overview answered private.
                    if (!landed) backend.listChangedElsewhere(listId, isPublic = true)
                    landed = true
                    throw FakeLibraryBackend.LostAnswer()
                }
                null
            }
            repository.saveList(listId, shown(), ListDraft(isPublic = true)) { outcomes += it }
            runCurrent()
            repository.refreshSummary()
            assertEquals(true, isShownPublic(), "an overview that answers during the send settles nothing")

            backend.gates.clear()
            held.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf("Unknown"), told())
            assertEquals(true, serverPublic())
            assertEquals(true, isShownPublic(), "the read that settles it is one that started after the end")
        }

    @Test
    fun aRefusalThatProvesNothingWasAppliedSettlesThePageAsItWas() =
        test {
            openedList()
            backend.intercept = { call ->
                if (isListWrite(call)) FakeLibraryBackend.error(HttpStatusCode.BadRequest, "invalid_name") else null
            }
            save(ListDraft(name = "Mine", isPublic = true))

            assertEquals(listOf("Rejected name"), told())
            assertEquals(false, serverPublic())
            assertEquals(false, isShownPublic(), "the page says what the server holds")
        }

    @Test
    fun theRepeatGoesOutAfterAReadSettledThePageAndTheFirstPrivateAnswerWasNotAboveThePublish() =
        test {
            openedList()
            losePublish()
            save(ListDraft(isPublic = true))
            backend.intercept = { null }
            assertEquals(false, isShownPublic(), "the read after the lost answer settled the page")

            repository.saveList(listId, ListHeader(listId, "Co-op", null, 0, false), ListDraft(isPublic = false)) {
                outcomes += it
            }
            runCurrent()
            advanceTimeBy(1.seconds)
            // The lost publish still names version 1, which the private no-op did not move, so the server takes it.
            backend.listChangedElsewhere(listId, isPublic = true)
            advanceUntilIdle()

            assertEquals(false, serverPublic(), "the player's last choice was private")
            assertEquals(2, log().count { it == unpublish })
        }

    @Test
    fun aRepeatThatFailsShowsPublicAgainUntilANewReadSettlesIt() =
        test {
            openedList()
            losePublish()
            val overview = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = overview
            save(ListDraft(isPublic = true))
            backend.intercept = { null }
            repository.saveList(listId, shown(), ListDraft(isPublic = false)) { outcomes += it }
            runCurrent()
            // The read asked for after the lost publish is older than the private answer, so it settles nothing. A
            // read that starts after it finds the list private and settles the page.
            backend.answerGates.clear()
            overview.complete(Unit)
            runCurrent()
            repository.refreshSummary()
            assertEquals(false, isShownPublic(), "a later read settled the page, and the repeat is still owed")

            // The publish lands late, and the repeat gets no answer.
            backend.listChangedElsewhere(listId, isPublic = true)
            backend.intercept = { call -> if (isListWrite(call)) throw FakeLibraryBackend.LostAnswer() else null }
            advanceTimeBy(20.seconds)
            runCurrent()
            backend.intercept = { null }
            advanceUntilIdle()

            assertEquals(true, serverPublic())
            assertEquals(true, isShownPublic(), "a repeat without an answer says nothing about the server")
            assertEquals(listOf("Unknown", "Saved"), told(), "and tells no closed form")
        }

    @Test
    fun theRepeatIsDroppedWhenThePlayerTouchedTheSwitchAgain() =
        test {
            openedList()
            losePublish()
            val overview = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = overview
            save(ListDraft(isPublic = true))
            backend.intercept = { null }
            repository.saveList(listId, shown(), ListDraft(isPublic = false)) { outcomes += it }
            runCurrent()
            advanceTimeBy(4.seconds)
            val slow = CompletableDeferred<Unit>()
            backend.answerGates["PATCH"] = slow
            repository.saveList(listId, ListHeader(listId, "Co-op", null, 0, false), ListDraft(isPublic = true)) {
                outcomes += it
            }
            runCurrent()
            advanceTimeBy(2.seconds)
            runCurrent()
            backend.answerGates.remove("PATCH")
            slow.complete(Unit)
            advanceUntilIdle()

            assertEquals(true, serverPublic(), "the newest choice is public, and the old repeat did not undo it")
        }

    @Test
    fun theRepeatSendsNothingAfterASignOut() =
        test {
            openedList()
            losePublish()
            val overview = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = overview
            save(ListDraft(isPublic = true))
            backend.intercept = { null }
            repository.saveList(listId, shown(), ListDraft(isPublic = false)) { outcomes += it }
            runCurrent()
            backend.seen.clear()
            session.value = AuthState.SignedOut
            advanceTimeBy(20.seconds)
            advanceUntilIdle()

            assertEquals(emptyList(), log())
        }

    @Test
    fun theRepeatSendsNothingAfterTheListWasDeleted() =
        test {
            openedList()
            losePublish()
            val overview = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = overview
            save(ListDraft(isPublic = true))
            backend.intercept = { null }
            repository.saveList(listId, shown(), ListDraft(isPublic = false)) { outcomes += it }
            runCurrent()
            repository.deleteList(listId)
            runCurrent()
            backend.seen.clear()
            advanceTimeBy(20.seconds)

            assertEquals(emptyList(), log().filter { it == unpublish })
        }

    @Test
    fun anOverviewAskedForBeforeANewerListReadNeverReplacesIt() =
        test {
            openedList()
            losePublish()
            val held = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = held
            repository.saveList(listId, shown(), ListDraft(isPublic = true)) { outcomes += it }
            while (outcomes.isEmpty()) {
                runCurrent()
                advanceTimeBy(50)
            }
            runCurrent()
            backend.intercept = { null }
            backend.listChangedElsewhere(listId, isPublic = true)
            advanceTimeBy(1.seconds)
            repository.saveList(listId, ListHeader(listId, "Co-op", null, 0, false), ListDraft(isPublic = true)) {
                outcomes += it
            }
            runCurrent()
            assertEquals(true, isShownPublic())

            backend.answerGates.clear()
            held.complete(Unit)
            advanceUntilIdle()

            assertEquals(true, serverPublic())
            assertEquals(true, isShownPublic(), "the slow overview is older than the list read")
        }

    @Test
    fun aNameRefusedTogetherWithTheSwitchTurnedOnSendsNothing() =
        test {
            openedList()
            save(ListDraft(name = "   ", isPublic = true))

            assertEquals(listOf("Rejected name"), told())
            assertEquals(emptyList(), log())
            assertEquals(false, isShownPublic())
        }

    @Test
    fun aCreateTheRepositoryResendsStillCarriesTheChoiceToBePublic() =
        test {
            repository.refreshSummary()
            var attempts = 0
            // The client's own three tries are lost, so the repository sends the list again with its ID.
            backend.intercept = { call ->
                if (call.method == "POST" && ++attempts <= 3) throw FakeLibraryBackend.LostAnswer() else null
            }
            val id = repository.createList("Co-op", null, isPublic = true)
            advanceUntilIdle()

            val creations = backend.seen.filter { it.method == "POST" && it.path.endsWith("/lists") }
            assertEquals(4, creations.size)
            assertEquals(List(4) { "true" }, creations.map { it.body?.get("public")?.toString() })
            assertEquals(true, serverPublic(id))
            assertEquals(true, isShownPublic(id))
        }

    private val private = ListHeader(listId, "Co-op", null, 0, false)
    private val public = ListHeader(listId, "Co-op", null, 0, true)

    private fun TestScope.press(
        saved: ListHeader,
        draft: ListDraft,
    ) = repository.saveList(listId, saved, draft) { outcomes += it }

    /** A publish without an answer, with the overview that follows it answering at once. */
    private fun TestScope.lost() {
        losePublish()
        save(ListDraft(isPublic = true))
        backend.intercept = { null }
        backend.seen.clear()
    }

    @Test
    fun theRepeatOfASessionThatEndedIsNotSentInTheNextSessionOfTheSameAccount() =
        test {
            openedList()
            lost()
            press(private, ListDraft(isPublic = false))
            runCurrent()
            advanceTimeBy(1.seconds)
            session.value = AuthState.SignedOut
            runCurrent()
            session.value = AuthState.SignedIn("ann")
            runCurrent()
            repository.refreshSummary()
            backend.seen.clear()
            advanceTimeBy(20.seconds)
            runCurrent()

            assertEquals(emptyList(), log().filter { it == unpublish }, "the session of the choice ended")
        }

    @Test
    fun theRepeatOfAnEndedSessionNeverUndoesTheNewestChoiceOfTheNextOne() =
        test {
            openedList()
            lost()
            press(private, ListDraft(isPublic = false))
            runCurrent()
            session.value = AuthState.SignedOut
            runCurrent()
            session.value = AuthState.SignedIn("ann")
            runCurrent()
            repository.refreshSummary()
            advanceTimeBy(1.seconds)
            press(private, ListDraft(isPublic = true))
            runCurrent()
            advanceTimeBy(20.seconds)
            runCurrent()

            assertEquals(true, serverPublic(), "the newest choice is public")
        }

    @Test
    fun theRepeatDueWhileADeleteIsStillWaitingIsNotSent() =
        test {
            openedList()
            lost()
            press(private, ListDraft(isPublic = false))
            runCurrent()
            val held = CompletableDeferred<Unit>()
            backend.gates["DELETE"] = held
            advanceTimeBy(4.seconds)
            repository.deleteList(listId)
            runCurrent()
            backend.seen.clear()
            advanceTimeBy(3.seconds)
            runCurrent()
            val whileWaiting = log()
            backend.gates.clear()
            held.complete(Unit)
            advanceUntilIdle()

            assertEquals(emptyList(), whileWaiting.filter { it == unpublish }, "no private choice for a list that goes")
            assertEquals(false, backend.lists.containsKey(listId))
        }

    @Test
    fun privatePressedTwiceBeforeTheRepeatStillGetsOneForTheLastPress() =
        test {
            openedList()
            val slow = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = slow
            lost()
            press(public, ListDraft(isPublic = false))
            runCurrent()
            advanceTimeBy(1.seconds)
            press(public, ListDraft(isPublic = false))
            runCurrent()
            advanceTimeBy(1.seconds)
            // The publish that was lost lands now.
            backend.listChangedElsewhere(listId, isPublic = true)
            advanceTimeBy(20.seconds)
            runCurrent()

            assertEquals(false, serverPublic(), "the player chose private twice")
            assertEquals(false, backend.seen.isEmpty())
        }

    @Test
    fun aLaterPublishStillWinsOverWhatIsOwed() =
        test {
            openedList()
            val slow = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = slow
            lost()
            press(public, ListDraft(isPublic = false))
            runCurrent()
            advanceTimeBy(1.seconds)
            press(private, ListDraft(isPublic = true))
            runCurrent()
            backend.answerGates.clear()
            slow.complete(Unit)
            advanceTimeBy(20.seconds)
            advanceUntilIdle()

            assertEquals(true, serverPublic(), "the newest choice is public")
        }

    @Test
    fun anOverviewAskedBeforeALostPublishEndedAndAnsweredAfterItSettlesNothing() =
        test {
            openedList()
            val patch = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = patch
            var landed = false
            backend.intercept = { call ->
                if (isListWrite(call)) {
                    if (!landed) backend.listChangedElsewhere(listId, isPublic = true)
                    landed = true
                    FakeLibraryBackend.error(HttpStatusCode.BadGateway, "bad_gateway")
                } else {
                    null
                }
            }
            repository.saveList(listId, shown(), ListDraft(isPublic = true)) { outcomes += it }
            runCurrent()
            val slow = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = slow
            backgroundScope.launch { repository.refreshSummary() }
            runCurrent()
            backend.gates.clear()
            backend.answerGates.clear()
            // Any overview asked for from here on fails, so only the old one could settle the page.
            val before = backend.intercept
            backend.intercept =
                { call -> if (call.path.endsWith("overview")) throw FakeLibraryBackend.LostAnswer() else before(call) }
            patch.complete(Unit)
            while (outcomes.isEmpty()) {
                runCurrent()
                advanceTimeBy(20)
            }
            runCurrent()
            slow.complete(Unit)
            runCurrent()

            assertEquals(true, isShownPublic(), "the old overview settles nothing")
        }

    @Test
    fun anOlderAnswerAfterANewerOverviewNeverReplacesIt() =
        test {
            openedList()
            val slow = CompletableDeferred<Unit>()
            backend.answerGates["PATCH"] = slow
            repository.saveList(listId, public, ListDraft(isPublic = false)) { outcomes += it }
            runCurrent()
            backend.listChangedElsewhere(listId, name = "Newer")
            backend.listChangedElsewhere(listId, isPublic = true)
            repository.refreshSummary()
            backend.answerGates.clear()
            slow.complete(Unit)
            runCurrent()

            assertEquals("Newer", shownName())
            assertEquals(true, isShownPublic())
        }

    @Test
    fun aPublishAndItsDeleteBothRefusedLeaveThePageToTheNextOverviewEvenWhenItIsNotModified() =
        test {
            openedList()
            val held = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = held
            press(private, ListDraft(isPublic = true))
            runCurrent()
            backend.gates["DELETE"] = held
            repository.deleteList(listId)
            runCurrent()
            backend.intercept = { call ->
                when {
                    call.method == "PATCH" || call.method == "DELETE" ->
                        FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate_limited")
                    call.path == "v1/me/library/overview" && call.ifNoneMatch != null ->
                        Reply(HttpStatusCode.NotModified, "")
                    else -> null
                }
            }
            backend.gates.clear()
            held.complete(Unit)
            advanceUntilIdle()
            repository.refreshSummary()
            advanceUntilIdle()

            assertEquals(false, isShownPublic(), "a read that started after settles the page")
        }

    private fun unchanged(call: Seen) =
        if (call.path.endsWith("overview") && call.ifNoneMatch != null) Reply(HttpStatusCode.NotModified, "") else null

    /** A publish of the session that ended ends while the first overview of the next session is on its way. */
    private suspend fun TestScope.nextSession(user: String) {
        openedList()
        val patch = CompletableDeferred<Unit>()
        backend.gates["PATCH"] = patch
        press(private, ListDraft(isPublic = true))
        runCurrent()
        session.value = AuthState.SignedOut
        runCurrent()
        session.value = AuthState.SignedIn(user)
        runCurrent()
        val slow = CompletableDeferred<Unit>()
        backend.answerGates["GET v1/me/library/overview"] = slow
        backgroundScope.launch { repository.refreshSummary() }
        runCurrent()
        backend.gates.clear()
        patch.complete(Unit)
        runCurrent()
        backend.answerGates.clear()
        slow.complete(Unit)
        advanceTimeBy(60.seconds)
        runCurrent()

        assertEquals(true, repository.memory.value.summary != null, "the first overview of the new session is shown")
    }

    @Test
    fun theFirstOverviewOfTheNextSessionOfTheSameAccountIsShownWhenAnOldPublishEndsMeanwhile() =
        test { nextSession("ann") }

    @Test
    fun theFirstOverviewOfTheNextSessionOfAnotherAccountIsShownWhenAnOldPublishEndsMeanwhile() =
        test { nextSession("bob") }

    @Test
    fun aNotModifiedAnswerDuringAPublishSettlesNothing() =
        test {
            openedList()
            val patch = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = patch
            backend.intercept = ::unchanged
            press(private, ListDraft(isPublic = true))
            runCurrent()
            repository.refreshSummary()
            val during = isShownPublic()
            // One that is asked now and answers after the publish ended without an answer settles nothing either.
            val slow = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = slow
            backgroundScope.launch { repository.refreshSummary() }
            runCurrent()
            backend.answerGates.clear()
            backend.intercept = { call ->
                when {
                    call.method == "PATCH" -> FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate_limited")
                    call.path.endsWith("overview") -> throw FakeLibraryBackend.LostAnswer()
                    else -> null
                }
            }
            backend.gates.clear()
            patch.complete(Unit)
            while (outcomes.isEmpty()) {
                runCurrent()
                advanceTimeBy(20)
            }
            slow.complete(Unit)
            runCurrent()
            val old = isShownPublic()
            backend.intercept = { null }
            advanceUntilIdle()
            repository.refreshSummary()

            assertEquals(listOf<Boolean?>(true, true, false), listOf(during, old, isShownPublic()))
        }

    @Test
    fun anOverviewAskedBeforeAPublishEndedWithoutAnAnswerIsDroppedAndDoesNotPutTheListBackAsPrivate() =
        test {
            openedList()
            val patch = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = patch
            var landed = false
            backend.intercept = { call ->
                when {
                    isListWrite(call) -> {
                        // It lands on the server, and the answer is a refusal that proves nothing.
                        if (!landed) backend.listChangedElsewhere(listId, isPublic = true)
                        landed = true
                        FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate_limited")
                    }
                    call.method == "DELETE" -> FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate_limited")
                    else -> null
                }
            }
            press(private, ListDraft(isPublic = true))
            runCurrent()
            // Asked now, answered after the publish ended, and it says private: the list was private when it was read.
            val slow = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = slow
            backgroundScope.launch { repository.refreshSummary() }
            runCurrent()
            // The delete ends the publish's save quietly, with no new read asked for, and is refused too.
            repository.deleteList(listId)
            runCurrent()
            backend.gates.clear()
            patch.complete(Unit)
            runCurrent()
            backend.answerGates.clear()
            slow.complete(Unit)
            runCurrent()

            assertEquals(true, serverPublic())
            assertEquals(true, isShownPublic(), "the old overview is dropped, so the page still says what may be")
        }
}
