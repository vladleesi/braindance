// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals

/** What overlaps an import: an older review, whose answers come late, and a change the player makes meanwhile. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportOverlapTest : ImportFixture() {
    private fun shownMoves() = state.rows.filter { it.leavesWishlist }.map { it.game.id.toLong() }

    private fun sentMoves() = server.sent.flatMap { it.fromWishlist }

    /** Opens the review while [server] holds a read of it, so that the review is still reading. */
    private fun TestScope.startAReviewThatWaits() {
        import.next()
        import.answer(LibraryStatus.Backlog)
        import.next()
        runCurrent()
    }

    /** Back to the question and into a second review, which reads all it needs. */
    private fun TestScope.reviewAgain() {
        import.back()
        import.next()
        runCurrent()
    }

    @Test
    fun anOlderReviewThatAnswersLateDoesNotHideAShownMove() =
        test {
            open()
            pick(1..3)
            val older = CompletableDeferred<Unit>()
            server.standingsGate = older
            startAReviewThatWaits()
            // Another device puts a pick on the wishlist, which only the newer review can see.
            server.library(ANN)[1L] = "wishlist"
            reviewAgain()
            assertEquals(listOf(1L), shownMoves())

            older.complete(Unit)
            runCurrent()
            import.startImport()
            advanceUntilIdle()

            assertEquals(listOf(1L), sentMoves())
        }

    @Test
    fun anOlderReviewThatTimesOutDoesNotHideAShownMove() =
        test {
            server.library(ANN)[1L] = "wishlist"
            open()
            pick(1..3)
            server.standingsGate = CompletableDeferred()
            startAReviewThatWaits()
            reviewAgain()
            assertEquals(listOf(1L), shownMoves())

            // The older read runs into its time limit.
            advanceUntilIdle()
            import.change(3, null)
            assertEquals(listOf(1L), shownMoves())
            import.startImport()
            advanceUntilIdle()

            assertEquals(listOf(1L), sentMoves())
        }

    @Test
    fun anOlderReviewThatAnswersLateSendsNoMoveThatWasNotShown() =
        test {
            server.library(ANN)[1L] = "wishlist"
            open()
            pick(1..101)
            val older = CompletableDeferred<Unit>()
            server.standingsGate = older
            // The older review reads its first hundred, with the game still on the wishlist, and waits for the rest.
            server.standingsBeforeGate = 1
            startAReviewThatWaits()
            server.library(ANN).remove(1L)
            import.back()
            import.back()
            import.toggle(101)
            import.next()
            import.next()
            runCurrent()
            assertEquals(emptyList(), shownMoves())

            older.complete(Unit)
            runCurrent()
            import.startImport()
            advanceUntilIdle()

            assertEquals(emptyList(), sentMoves())
        }

    @Test
    fun anOlderReviewThatTimesOutSendsNoMoveThatWasNotShown() =
        test {
            server.library(ANN)[1L] = "wishlist"
            open()
            pick(1..101)
            server.standingsGate = CompletableDeferred()
            server.standingsBeforeGate = 1
            startAReviewThatWaits()
            server.library(ANN).remove(1L)
            // Without the game it still waits for, the older reading covers every pick.
            import.back()
            import.back()
            import.toggle(101)
            import.next()
            import.next()
            runCurrent()

            advanceUntilIdle()

            assertEquals(
                GameStanding.NotInLibrary,
                state.standings[1],
                "the newer reading stays",
            )
            assertEquals(emptyList(), shownMoves())
            import.startImport()
            advanceUntilIdle()
            assertEquals(emptyList(), sentMoves())
        }

    private fun standingOf(gameId: Long) =
        library.memory.value.games[gameId]
            ?.standing

    @Test
    fun aChangeConfirmedWhileABatchWasOnItsWayWinsOverItsAnswer() =
        test {
            open()
            val answer = CompletableDeferred<Unit>()
            server.batches += Batch.SaveThenHold(answer)
            pickAndImport(1..3)
            runCurrent()
            library.setStatus(1L, LibraryStatus.Playing)
            runCurrent()

            answer.complete(Unit)
            runCurrent()

            assertEquals(GameStanding.InCollection(LibraryStatus.Playing), standingOf(1L))
            assertEquals(ImportStep.Done, state.step)
            assertEquals(listOf(ImportPlace("backlog", 3)), state.places)
            assertEquals(3, state.imported)
        }

    @Test
    fun aGameThePlayerRemovesWhileItsBatchIsAnsweredStillCountsAsImported() =
        test {
            open()
            val answer = CompletableDeferred<Unit>()
            server.batches += Batch.SaveThenHold(answer)
            pickAndImport(1..3)
            runCurrent()
            library.removeFromCollection(1L)
            runCurrent()

            answer.complete(Unit)
            runCurrent()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(3, state.imported)
            assertEquals(listOf(ImportPlace("backlog", 3)), state.places)
        }

    @Test
    fun aGameFoundAgainAndRemovedMeanwhileStillCountsAsFoundAgain() =
        test {
            open()
            server.batches += List(3) { Batch.SaveAndDrop }
            pickAndImport(1..3)
            advanceUntilIdle()
            server.now = "2026-12-30T11:00:00Z"
            val answer = CompletableDeferred<Unit>()
            server.batches += Batch.SaveThenHold(answer)
            import.saveRest()
            runCurrent()
            library.removeFromCollection(1L)
            runCurrent()

            answer.complete(Unit)
            runCurrent()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(3 to 0, state.foundAgain to state.unchanged)
            assertEquals(0, state.already)
        }

    @Test
    fun aChangeStillOnItsWayWhenTheBatchIsAnsweredWinsAsWell() =
        test {
            open()
            val answer = CompletableDeferred<Unit>()
            server.batches += Batch.SaveThenHold(answer)
            pickAndImport(1..3)
            runCurrent()
            val change = CompletableDeferred<Unit>()
            server.entryGate = change
            library.setStatus(1L, LibraryStatus.Playing)
            runCurrent()

            answer.complete(Unit)
            runCurrent()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(listOf(ImportPlace("backlog", 3)), state.places)
            change.complete(Unit)
            runCurrent()
            assertEquals(GameStanding.InCollection(LibraryStatus.Playing), standingOf(1L))
        }
}
