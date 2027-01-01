// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Taking an import back, from the offer to what the library shows afterwards. */
internal class ImportUndoTest : ImportFixture() {
    private val undoRequests get() = server.requests.count { "imports/undo" in it }
    private val undo get() = checkNotNull(state.undo)

    private fun TestScope.imported(games: IntRange = 1..5): String {
        pickAndImport(games)
        advanceUntilIdle()
        return server.sent.last().importId
    }

    private fun TestScope.undoIt(importId: String) {
        import.undoSteps.undo(importId)
        advanceUntilIdle()
    }

    private fun TestScope.retry() {
        import.undoSteps.retry()
        advanceUntilIdle()
    }

    @Test
    fun aFinishedImportIsOfferedForUndoOnItsResultAndOnTheFirstScreen() =
        test {
            open()

            val id = imported()

            assertEquals(id, state.result?.id)
            assertEquals(5, state.result?.added)
            assertContentEquals(listOf(id), state.recent.map { it.id })
            import.leave()
            assertContentEquals(listOf(id), state.recent.map { it.id }, "The first screen never loses the list.")
            assertNull(state.result)
        }

    @Test
    fun anImportThePlayerStoppedIsOffered() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.batches.add(Batch.Hold(gate))
            pickAndImport(1..150)
            runCurrent()

            import.stop()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(100, state.result?.added)
        }

    @Test
    fun noUndoIsOfferedOnAResultWithAGameNobodyKnowsAbout() =
        test {
            open()
            server.batches.add(Batch.Save)
            repeat(3) { server.batches.add(Batch.SaveAndDrop) }
            pickAndImport(1..150)
            advanceUntilIdle()
            assertEquals(ImportStep.Stopped, state.step)

            import.stopHere()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertNull(state.result, "The rest of the save may still be on its way.")
            assertEquals(1, state.recent.size)
        }

    /** Undoing the second one would leave the first one's games. */
    @Test
    fun noUndoIsOfferedOnAResultOfTwoImports() =
        test {
            open()
            server.batches.add(Batch.Save)
            server.batches.add(Batch.Refuse(HttpStatusCode.Conflict, "import_closed"))
            pickAndImport(1..150)
            advanceUntilIdle()

            import.saveRest()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertNull(state.result)
            assertEquals(2, state.recent.size)
        }

    /** The first part may be in the library under an ID that the result knows nothing of. */
    @Test
    fun noUndoIsOfferedAfterALostPartOfTheImportWentUnderAnotherId() =
        test {
            open()
            repeat(3) { server.batches.add(Batch.SaveAndDrop) }
            pickAndImport(1..150)
            advanceUntilIdle()
            // More than a day later the server takes no more games for that ID.
            server.now = "2026-12-30T11:00:00Z"

            import.saveRest()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(
                2,
                server.sent
                    .map { it.importId }
                    .distinct()
                    .size,
            )
            assertNull(state.result)
        }

    @Test
    fun noUndoIsOfferedWhileTheServerOffersNone() =
        test {
            open()
            server.undoUntil = null

            imported()

            assertNull(state.result)
        }

    /** Another tab or device took it back while this one was saving. */
    @Test
    fun aSaveOfAnImportThatWasUndoneGoesOnUnderANewId() =
        test {
            open()
            server.batches.add(Batch.Save)
            server.batches.add(Batch.Refuse(HttpStatusCode.Conflict, "import_undone"))
            pickAndImport(1..150)
            advanceUntilIdle()
            assertEquals(ImportStopReason.NewImport, state.stop)

            import.saveRest()
            advanceUntilIdle()

            assertEquals(
                2,
                server.sent
                    .map { it.importId }
                    .distinct()
                    .size,
            )
            assertEquals(ImportStep.Done, state.step)
        }

    @Test
    fun anUndoIsAskedAgainUntilTheServerSaysItIsDone() =
        test {
            open()
            server.library(ANN)[9] = "playing"
            val id = imported()
            server.undoPerCall = 2

            undoIt(id)

            assertEquals(3, undoRequests)
            assertFalse(undo.running)
            assertTrue(undo.progress?.done == true)
            assertEquals(5, undo.progress?.undone)
            assertEquals(mapOf(9L to "playing"), server.library(ANN).toMap())
            assertNull(state.recent.single().undoUntil)
        }

    @Test
    fun aGameChangedSinceStaysAndIsNamed() =
        test {
            open()
            val id = imported()
            server.library(ANN)[2] = "completed"
            server.library(ANN).remove(3)

            undoIt(id)

            val progress = checkNotNull(undo.progress)
            assertEquals(3, progress.undone)
            assertEquals(2, progress.kept)
            assertEquals(listOf("completed", null), progress.keptGames.map { it.status })
            assertEquals(mapOf(2L to "completed"), server.library(ANN).toMap())
        }

    @Test
    fun aLostAnswerCountsNothingTwice() =
        test {
            open()
            val id = imported()
            server.undoPerCall = 3
            server.undos.add(Undo.TakeAndDrop)

            undoIt(id)

            assertEquals(ImportStopReason.Connection, undo.stop)
            assertFalse(undo.running)
            assertNull(undo.progress)
            assertEquals(1, undoRequests, "Nothing is asked again by itself.")

            retry()

            assertEquals(5, undo.progress?.undone)
            assertEquals(0, undo.progress?.kept)
            assertTrue(undo.progress?.done == true)
        }

    @Test
    fun tooManyRequestsSayWhenToGoOn() =
        test {
            open()
            val id = imported()
            server.undos.add(Undo.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", retryAfter = "30"))

            undoIt(id)

            assertEquals(clock.now() + 30.seconds, undo.retryAt)
            assertEquals(ImportStopReason.Other, undo.stop)
            assertEquals(1, undoRequests)
        }

    @Test
    fun aBusyLibraryIsAskedTwiceMoreBeforeTheUndoStops() =
        test {
            open()
            val id = imported()
            repeat(2) { server.undos.add(Undo.Refuse(HttpStatusCode.ServiceUnavailable, "library_busy")) }

            undoIt(id)

            assertEquals(3, undoRequests)
            assertTrue(undo.progress?.done == true)

            import.undoSteps.close()
            advanceUntilIdle()
            val again = imported(6..7)
            repeat(3) { server.undos.add(Undo.Refuse(HttpStatusCode.ServiceUnavailable, "library_busy")) }

            undoIt(again)

            assertEquals(6, undoRequests)
            assertEquals(ImportStopReason.Other, undo.stop)
        }

    @Test
    fun anUndoTheServerRefusesForGoodIsNotAskedAgain() =
        test {
            open()
            val id = imported()
            server.undoUntil = null

            undoIt(id)
            retry()

            assertTrue(undo.unavailable)
            assertFalse(undo.running)
            assertEquals(1, undoRequests)
            assertNull(state.recent.single().undoUntil)
        }

    @Test
    fun leavingThePageStopsTheUndoAfterTheRequestThatIsOut() =
        test {
            open()
            val id = imported()
            server.undoPerCall = 2
            val gate = CompletableDeferred<Unit>()
            server.undos.add(Undo.Hold(gate))
            import.undoSteps.undo(id)
            runCurrent()

            import.undoSteps.leave()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, undoRequests)
            assertFalse(undo.running)
            assertNull(undo.stop)
            assertEquals(2, undo.progress?.undone, "The answer that came is still the truth.")

            retry()

            assertEquals(3, undoRequests)
            assertTrue(undo.progress?.done == true)
        }

    /** Leaving and coming back quickly must not put two requests out. */
    @Test
    fun aRequestThatIsStillOutIsWaitedForBeforeTheNextOne() =
        test {
            open()
            val id = imported()
            val gate = CompletableDeferred<Unit>()
            server.undos.add(Undo.Hold(gate))
            import.undoSteps.undo(id)
            runCurrent()

            import.undoSteps.leave()
            import.undoSteps.retry()
            runCurrent()

            assertEquals(1, undoRequests)
            gate.complete(Unit)
            advanceUntilIdle()
        }

    @Test
    fun closingAFinishedUndoLeavesTheResultThatIsNoLongerTrue() =
        test {
            open()
            val id = imported()
            undoIt(id)

            import.undoSteps.close()
            advanceUntilIdle()

            assertNull(state.undo)
            assertEquals(ImportStep.Platform, state.step)
            assertNull(state.recent.single().undoUntil)
        }

    @Test
    fun oneUndoRunsAtATimeAndNoneFromInsideAnImport() =
        test {
            open()
            val id = imported()
            import.leave()
            import.choosePlatform(ImportPlatform.PlayStation)
            advanceUntilIdle()

            undoIt(id)

            assertNull(state.undo)
            assertEquals(0, undoRequests)
        }

    @Test
    fun aSessionThatEndsStopsTheUndoAndTheSameAccountGoesOn() =
        test {
            open()
            val id = imported()
            server.undoPerCall = 2
            val gate = CompletableDeferred<Unit>()
            server.undos.add(Undo.Hold(gate))
            import.undoSteps.undo(id)
            runCurrent()

            sessionEndsByItself()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, undoRequests)
            assertNull(state.undo, "A visitor without a session is shown nothing of it.")
            assertTrue(state.recent.isEmpty())

            signIn(ANN)

            assertEquals(ImportStopReason.SignedOut, undo.stop)
            assertFalse(undo.running)
            retry()
            assertTrue(undo.progress?.done == true)
        }

    @Test
    fun anotherAccountSeesNothingOfAnUndo() =
        test {
            open()
            val id = imported()
            server.undos.add(Undo.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", retryAfter = "30"))
            undoIt(id)
            sessionEndsByItself()

            signIn(BOB)

            assertNull(state.undo)
            assertTrue(state.recent.isEmpty())
        }

    @Test
    fun importsSwitchedOffStillShowWhatCanBeUndone() =
        test {
            open()
            val id = imported()
            server.open = false
            import.leave()
            import.refresh()
            advanceUntilIdle()
            assertEquals(ImportGate.Closed, state.gate)

            assertContentEquals(listOf(id), state.recent.map { it.id })
            undoIt(id)

            assertTrue(undo.progress?.done == true)
        }

    /** Switched off in the middle of a save, the page can still hold where that save stopped. */
    @Test
    fun anUndoWorksWhileImportsAreSwitchedOff() =
        test {
            open()
            server.batches.add(Batch.Save)
            server.batches.add(Batch.Refuse(HttpStatusCode.ServiceUnavailable, "imports_off"))
            pickAndImport(1..150)
            advanceUntilIdle()
            server.open = false
            import.refresh()
            advanceUntilIdle()
            assertEquals(ImportStep.Stopped, state.step)
            assertEquals(ImportGate.Closed, state.gate)

            undoIt(state.recent.single().id)

            assertTrue(undo.progress?.done == true)
        }

    @Test
    fun anAnswerLostAfterThePageWasLeftStillMakesTheLibraryReadAgain() =
        test {
            open()
            val id = imported()
            library.readGame(1)
            val gate = CompletableDeferred<Unit>()
            server.undos.add(Undo.Hold(gate, Undo.TakeAndDrop))
            import.undoSteps.undo(id)
            runCurrent()

            import.undoSteps.leave()
            gate.complete(Unit)
            advanceUntilIdle()

            assertNull(library.memory.value.games[1], "The server may have taken the game back.")
            assertTrue(undo.unsure)
        }

    /** Only an answer gives the totals. Without one, what was counted is the least that was taken back. */
    @Test
    fun aCountIsUnsureAfterALostAnswerUntilTheNextAnswer() =
        test {
            open()
            val id = imported()
            server.undoPerCall = 2
            server.undos.add(Undo.Answer)
            server.undos.add(Undo.TakeAndDrop)

            undoIt(id)

            assertEquals(2, undo.progress?.undone)
            assertTrue(undo.unsure)
            server.undos.add(Undo.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", retryAfter = "30"))
            retry()
            assertTrue(undo.unsure, "A refusal says nothing about the answer that was lost.")
            retry()
            assertFalse(undo.unsure)
            assertEquals(5, undo.progress?.undone)
        }

    @Test
    fun aCountStaysExactAfterARefusalAndNotAfterAServerFailure() =
        test {
            open()
            val id = imported()
            server.undoPerCall = 2
            server.undos.add(Undo.Answer)
            repeat(3) { server.undos.add(Undo.Refuse(HttpStatusCode.ServiceUnavailable, "library_busy")) }

            undoIt(id)

            assertFalse(undo.unsure)
            server.undos.add(Undo.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", retryAfter = "30"))
            retry()
            assertFalse(undo.unsure)
            server.undos.add(Undo.Refuse(HttpStatusCode.InternalServerError, "internal"))
            retry()
            assertTrue(undo.unsure)
        }

    @Test
    fun theLibraryShowsTheTruthAfterAnUndo() =
        test {
            open()
            val id = imported()
            library.refreshSummary()
            library.readGame(1)
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Backlog),
                library.memory.value.games[1]
                    ?.standing,
            )
            val importRevision = library.memory.value.importRevision

            undoIt(id)

            assertNull(library.memory.value.games[1], "What was held about the game is no longer current.")
            assertTrue(library.memory.value.importRevision > importRevision, "The pages left open read again.")
            library.readGame(1)
            assertEquals(
                GameStanding.NotInLibrary,
                library.memory.value.games[1]
                    ?.standing,
            )
            library.refreshSummary(maxAge = 60.seconds)
            assertEquals(
                0,
                library.memory.value.summary
                    ?.collectionTotal,
            )
        }

    @Test
    fun aGameReadThatTheUndoOvertookIsMadeAgain() =
        test {
            open()
            val id = imported()
            val gate = CompletableDeferred<Unit>()
            server.gameStateGate = gate
            val reads = { server.requests.count { "v1/me/games/1 " in it } }
            val before = reads()
            launch { library.readGame(1) }
            runCurrent()
            server.gameStateGate = null

            // Only what is due runs, so that the held read is not timed out and asked again.
            import.undoSteps.undo(id)
            runCurrent()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(before + 2, reads())
            assertNotNull(library.memory.value.games[1])
        }
}
