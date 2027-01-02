// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What the library reports to visit counting: one `library_add` when the server confirms that a game entered the
 * library because of a press in this page, and nothing for an Undo, a move, a removal, or a refused save.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RemoteLibraryRepositoryAnalyticsTest : OtherDeviceFixture() {
    private fun added(status: String) = "library_add" to mapOf("status" to status)

    private fun reported() = analytics.reported

    @Test
    fun aConfirmedAddToTheCollectionAndToTheWishlistIsReportedOnceEachAndNotBeforeTheAnswer() =
        test {
            known()
            known(SECOND_GAME)
            val gate = hold("PATCH v1/me/library")

            repository.setStatus(GAME, LibraryStatus.Backlog)
            repository.setStatus(SECOND_GAME, LibraryStatus.Wishlist)
            runCurrent()
            assertEquals(emptyList(), reported(), "the press is not the confirmation")
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf(added("backlog"), added("wishlist")), reported().sortedBy { it.second["status"] })
        }

    @Test
    fun aStatusChangedBeforeTheRequestLeavesGivesOneEventWithTheLastStatus() =
        test {
            known()

            repository.setStatus(GAME, LibraryStatus.Playing)
            repository.setStatus(GAME, LibraryStatus.Completed)
            advanceUntilIdle()

            assertEquals(listOf(added("completed")), reported())
        }

    @Test
    fun aStatusChangedDuringTheRequestGivesOneEventWithTheFirstAndTheSecondRoundIsAMove() =
        test {
            known()
            val gate = hold("PATCH v1/me/library")
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()

            repository.setStatus(GAME, LibraryStatus.Completed)
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals("completed", backend.statuses[GAME], "both changes were sent")
            assertEquals(listOf(added("playing")), reported())
        }

    @Test
    fun aPressTakenBackBeforeItWasSentReportsNothing() =
        test {
            known()

            repository.setStatus(GAME, LibraryStatus.Wishlist)
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }

    @Test
    fun theUndoOfAnAddReportsNoSecondEventAndTheUndoOfARemovalIsNotAnAdd() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            analytics.clear()
            repository.undo(checkNotNull(repository.notice.value).id)
            advanceUntilIdle()
            assertEquals(emptyList(), reported(), "the Undo of an add")

            // A game that was in the collection, removed, and then put back by Undo.
            backend.statuses[SECOND_GAME] = "playing"
            known(SECOND_GAME)
            repository.removeFromCollection(SECOND_GAME)
            advanceUntilIdle()
            assertEquals(null, backend.statuses[SECOND_GAME], "the removal reached the server")
            repository.undo(checkNotNull(repository.notice.value).id)
            advanceUntilIdle()
            assertEquals("playing", backend.statuses[SECOND_GAME], "the Undo put it back")
            assertEquals(emptyList(), reported(), "the Undo of a removal from the collection")

            val third = 9L
            backend.statuses[third] = "wishlist"
            known(third)
            repository.removeFromWishlist(third)
            advanceUntilIdle()
            repository.undo(checkNotNull(repository.notice.value).id)
            advanceUntilIdle()
            assertEquals("wishlist", backend.statuses[third], "the Undo put it back")
            assertEquals(emptyList(), reported(), "the Undo of a removal from the wishlist")
        }

    @Test
    fun aMoveInEitherDirectionAndARemovalReportNothing() =
        test {
            backend.statuses[GAME] = "wishlist"
            backend.statuses[SECOND_GAME] = "playing"
            known()
            known(SECOND_GAME)

            repository.setStatus(GAME, LibraryStatus.Playing)
            repository.setStatus(SECOND_GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            repository.setStatus(SECOND_GAME, LibraryStatus.Dropped)
            advanceUntilIdle()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }

    @Test
    fun aSaveTheServerRefusedReportsNothing() =
        test {
            known()
            backend.intercept = { call ->
                FakeLibraryBackend
                    .error(
                        HttpStatusCode.UnprocessableEntity,
                        "invalid",
                    ).takeIf { call.method == "PATCH" }
            }

            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }

    @Test
    fun anAddThatAnotherDeviceAlreadyMadeIsNotCountedAsThisPagesAdd() =
        test {
            known()
            anotherDeviceSets("wishlist")

            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()

            assertEquals(emptyList(), reported(), "the server kept their entry, and the save was refused")
        }

    @Test
    fun aReadThatLandsDuringTheRequestDoesNotTurnTheAddIntoAMove() =
        test {
            known()
            // The server applies the save, and its answer is held. A read made meanwhile already finds the new entry.
            val answer = CompletableDeferred<Unit>()
            backend.answerGates["PATCH v1/me/library/7"] = answer
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            assertEquals("wishlist", backend.statuses[GAME], "the server applied the add")
            scope.launch { repository.readGame(GAME) }
            runCurrent()

            answer.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf(added("wishlist")), reported(), "judged by what the page knew at the press")
        }

    @Test
    fun anAnswerForAnAccountThatWasSignedOutMeanwhileReportsNothing() =
        test {
            known()
            val gate = hold("PATCH v1/me/library")
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()

            session.value = AuthState.SignedOut
            repository.sessionEnded()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }

    // The rows the phones' offline library is held to in OfflineLibraryCountingRulesTest, as the web answers them.

    @Test
    fun aStatusChangeAfterTheUndoOfASentRemovalReportsNothing() =
        test {
            backend.statuses[GAME] = "playing"
            known()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            repository.undo(checkNotNull(repository.notice.value).id)
            advanceUntilIdle()

            repository.setStatus(GAME, LibraryStatus.Completed)
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }

    @Test
    fun anUndoOnItsWayThenAStatusChangeReportsNothing() =
        test {
            backend.statuses[GAME] = "playing"
            known()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            val gate = hold("PATCH v1/me/library")
            repository.undo(checkNotNull(repository.notice.value).id)
            runCurrent()

            repository.setStatus(GAME, LibraryStatus.Completed)
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals("completed", backend.statuses[GAME])
            assertEquals(emptyList(), reported())
        }

    @Test
    fun anAddOnItsWayThenRemovedAndPutBackIsOneAdd() =
        test {
            known()
            val gate = hold("PATCH v1/me/library")
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()

            repository.removeFromCollection(GAME)
            repository.undo(checkNotNull(repository.notice.value).id)
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf(added("playing")), reported())
        }

    @Test
    fun anAddOfAGameAnotherDeviceHadAddedReportsNothing() =
        test {
            known()
            anotherDeviceSets("playing")

            repository.setStatus(GAME, LibraryStatus.Completed)
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }
}
