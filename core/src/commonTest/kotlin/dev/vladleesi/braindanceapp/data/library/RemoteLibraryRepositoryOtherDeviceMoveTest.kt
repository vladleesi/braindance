// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private val PLAYING = GameStanding.InCollection(LibraryStatus.Playing)
private val COMPLETED = GameStanding.InCollection(LibraryStatus.Completed)
private val DROPPED = GameStanding.InCollection(LibraryStatus.Dropped)

/**
 * A tab moves a game from the status it shows while another device has moved, edited or removed it. A move names the
 * version this tab knows, and when the server says another device changed the game it looks again: the same status with
 * a newer version is sent once more, any other status is kept.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RemoteLibraryRepositoryOtherDeviceMoveTest : OtherDeviceFixture() {
    private val wishlistPage = ShelfRequest(wishlist = true, status = null, sort = LibrarySort.Added, null, null)
    private val collectionPage = ShelfRequest(wishlist = false, status = null, sort = LibrarySort.Added, null, null)

    @Test
    fun aMoveFromAStaleWishlistNeverOverwritesACompletedGame() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val readVersion = backend.versionOf(GAME)
            anotherDeviceSets("completed")
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(listOf(etag(readVersion)), saves().map { it.ifMatch }, "one save, with the version it knew")
            assertTheEntryIsStillThere("completed", "the entry the other device completed")
            assertEquals(COMPLETED, record()?.standing, "the tab shows what the server holds")
            assertRefused("the move was not saved")
        }

    @Test
    fun aMoveFromTheWishlistWhenAnotherDeviceEditedTheGameIsSentAgainWithTheNewVersion() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val readVersion = backend.versionOf(GAME)
            anotherDeviceSets("wishlist")
            val newVersion = backend.versionOf(GAME)
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(listOf(etag(readVersion), etag(newVersion)), saves().map { it.ifMatch })
            assertTheEntryIsStillThere("playing", "the notes the other device added")
            assertEquals(PLAYING, record()?.standing)
            assertEquals(LibraryNoticeContent.MovedFromWishlist(LibraryStatus.Playing), noticeContent())
            assertTrue(repository.notice.value?.canUndo == true)
        }

    @Test
    fun aMoveToTheStatusAnotherDeviceAlreadyGaveTheGameIsNotAFailureAndIsSentOnce() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            backend.changedElsewhere(GAME, "playing")
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(1, saves().size)
            assertEquals(PLAYING, record()?.standing)
            assertEquals(LibraryNoticeContent.MovedFromWishlist(LibraryStatus.Playing), noticeContent())
            assertTrue(repository.notice.value?.canUndo == true, "nothing is deleted by taking the move back")
        }

    @Test
    fun aMoveOfAGameAnotherDeviceRemovedAddsItAgainWithACreatingSave() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val readVersion = backend.versionOf(GAME)
            backend.removedElsewhere(GAME)
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(listOf(etag(readVersion), null), saves().map { it.ifMatch })
            assertEquals(listOf(null, "*"), saves().map { it.ifNoneMatch })
            assertEquals("playing", backend.statuses[GAME])
            assertEquals(PLAYING, record()?.standing)
            assertTrue(repository.notice.value?.canUndo == true)
        }

    @Test
    fun aMoveOfAGameKnownFromAPageReadsItsVersionFirstAndSendsIt() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            backend.changedElsewhere(GAME, "playing")
            val movedVersion = backend.versionOf(GAME)
            repository.shelf(collectionPage)
            val readsBefore = asks().size
            repository.setStatus(GAME, LibraryStatus.Dropped)
            advanceUntilIdle()
            assertEquals(readsBefore + 1, asks().size, "one read of the game before the save")
            assertEquals(listOf(etag(movedVersion)), saves().map { it.ifMatch }, "the version the read gave")
            assertEquals(DROPPED, record()?.standing)
        }

    @Test
    fun aMoveOfAGameKnownFromAPageIsCreatedWhenTheGameTurnsOutToBeGone() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            backend.changedElsewhere(GAME, "playing")
            repository.shelf(collectionPage)
            backend.removedElsewhere(GAME)
            val asksBefore = asks().size
            repository.setStatus(GAME, LibraryStatus.Dropped)
            advanceUntilIdle()
            assertEquals(asksBefore + 1, asks().size, "the one read before the save found the game gone")
            assertEquals(listOf("*"), saves().map { it.ifNoneMatch }, "the save may only create")
            assertEquals("dropped", backend.statuses[GAME])
            assertEquals(DROPPED, record()?.standing)
            assertTrue(repository.notice.value?.canUndo == true)
        }

    @Test
    fun aMoveOfAGameKnownFromAPageIsRefusedWhenItMovedAgainSince() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            backend.changedElsewhere(GAME, "playing")
            repository.shelf(collectionPage)
            anotherDeviceSets("completed")
            repository.setStatus(GAME, LibraryStatus.Dropped)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), saves(), "nothing is sent over what the read found")
            assertTheEntryIsStillThere("completed", "the entry the other device completed")
            assertEquals(COMPLETED, record()?.standing)
            assertRefused("the move was not saved")
        }

    @Test
    fun aMoveOfAGameKnownFromAPageThatTheServerCannotBeAskedAboutSaysTheNetworkFailed() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            backend.changedElsewhere(GAME, "playing")
            repository.shelf(collectionPage)
            backend.intercept = { call -> if (call.method == "GET") throw FakeLibraryBackend.LostAnswer() else null }
            repository.setStatus(GAME, LibraryStatus.Dropped)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), saves())
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Network), noticeContent())
        }

    @Test
    fun aMoveOfAGameKnownFromAPageEndsTheSessionWhenTheServerRefusesTheCheck() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            backend.changedElsewhere(GAME, "playing")
            repository.shelf(collectionPage)
            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.Unauthorized, "unauthorized").takeIf { call.method == "GET" }
            }
            repository.setStatus(GAME, LibraryStatus.Dropped)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), saves())
            assertEquals(1, sessionEndedCalls, "the refusal of the check ends the session as a refused save would")
        }

    @Test
    fun aNormalMoveSendsOneRequestAndTheNextNamesTheVersionTheSaveReturned() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val readVersion = backend.versionOf(GAME)
            val seenBefore = backend.seen.size
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(listOf("PATCH v1/me/library/7"), backend.seen.drop(seenBefore).map { it.toString() })
            assertEquals(etag(readVersion), saves().single().ifMatch)
            val saved = backend.versionOf(GAME)
            repository.setStatus(GAME, LibraryStatus.Dropped)
            advanceUntilIdle()
            assertEquals(listOf(etag(readVersion), etag(saved)), saves().map { it.ifMatch })
            assertEquals(DROPPED, record()?.standing)
        }

    @Test
    fun theFirstSaveOfAKnownMissingGameMayOnlyCreateAndTheNextNamesTheVersionItReturned() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            val created = backend.versionOf(GAME)
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(listOf(null, etag(created)), saves().map { it.ifMatch })
            assertEquals(listOf("*", null), saves().map { it.ifNoneMatch })
        }

    @Test
    fun anOlderPageThatLandsAfterANewerReadNeverMakesTheMoveOverwriteTheNewerStatus() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            time += 61.seconds
            val page = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library"] = page
            scope.launch { repository.shelf(wishlistPage) }
            runCurrent()
            backend.changedElsewhere(GAME, "completed")
            repository.readGame(GAME)
            runCurrent()
            assertEquals(COMPLETED, record()?.standing, "the newer read shows Completed")
            page.complete(Unit)
            advanceUntilIdle()
            assertEquals(GameStanding.OnWishlist, record()?.standing, "the older page shows the wishlist again")
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), saves(), "no save over the Completed game")
            assertEquals("completed", backend.statuses[GAME])
            assertEquals(COMPLETED, record()?.standing)
            assertRefused("the move was not saved")
        }

    @Test
    fun aReadThatLandsWhileTheSaveIsHeldNeverMakesTheSaveBeSentAgainOverTheNewerStatus() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val readVersion = backend.versionOf(GAME)
            time += 61.seconds
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            backend.changedElsewhere(GAME, "completed")
            repository.readGame(GAME)
            runCurrent()
            backend.changedElsewhere(GAME, "completed")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(etag(readVersion)), saves().map { it.ifMatch }, "one save, with the version it knew")
            assertEquals("completed", backend.statuses[GAME])
            assertEquals(COMPLETED, record()?.standing)
            assertRefused("the move was not saved")
        }

    @Test
    fun aBurstIsSentAgainWithOnlyTheNewestPickAndTheNewVersionWhenTheGameWasOnlyEdited() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val readVersion = backend.versionOf(GAME)
            anotherDeviceSets("wishlist")
            val editedVersion = backend.versionOf(GAME)
            val first = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            repository.setStatus(GAME, LibraryStatus.Dropped)
            first.complete(Unit)
            advanceUntilIdle()
            assertEquals(
                listOf(etag(readVersion), etag(editedVersion)),
                saves().map { it.ifMatch },
                "the first pick, then only the newest",
            )
            assertEquals(listOf("playing", "dropped"), saves().map { it.sentStatus() })
            assertTheEntryIsStillThere("dropped", "the notes the other device added")
            assertEquals(DROPPED, record()?.standing)
            assertTrue(repository.notice.value?.canUndo == true)
        }

    @Test
    fun aBurstDropsTheQueuedPickTooWhenTheRetryFindsTheGameMovedToAnotherStatus() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val readVersion = backend.versionOf(GAME)
            anotherDeviceSets("wishlist")
            val editedVersion = backend.versionOf(GAME)
            val first = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            repository.setStatus(GAME, LibraryStatus.Dropped)
            val second = hold(savePrefix)
            first.complete(Unit)
            runCurrent()
            assertEquals(2, saves().size, "the retry is on its way and held")
            anotherDeviceSets("completed")
            second.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(etag(readVersion), etag(editedVersion)), saves().map { it.ifMatch }, "no third save")
            assertTheEntryIsStillThere("completed", "the entry the other device completed")
            assertEquals(COMPLETED, record()?.standing)
            assertRefused("the picks were not saved")
        }

    @Test
    fun aRemovalQueuedBehindAMoveStillRemovesAGameAnotherDeviceOnlyEdited() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            anotherDeviceSets("wishlist")
            val editedVersion = backend.versionOf(GAME)
            val move = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            repository.removeFromCollection(GAME)
            move.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, saves().size, "the refused move is not sent again, because a removal replaced it")
            assertEquals(listOf<String?>(etag(editedVersion)), removals().map { it.ifMatch })
            assertNull(backend.statuses[GAME], "the player removed the game, and its status had not changed")
        }

    @Test
    fun aMoveIsRefusedWithoutSendingAnythingMoreWhenTheServerKeepsRefusingAnUnchangedGame() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            backend.intercept = { call ->
                if (call.method == "PATCH") FakeLibraryBackend.error(HttpStatusCode.PreconditionFailed, "pf") else null
            }
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(1, saves().size, "the version did not move, so there is nothing to try again")
            assertRefused("the move was not saved")
        }

    @Test
    fun aMoveIsNotSentAgainAfterATooManyRequestsAnswerEvenWhenTheGameMoved() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            anotherDeviceSets("wishlist")
            backend.intercept = { call ->
                if (call.method == "PATCH") FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate") else null
            }
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(1, saves().size)
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.TooManyRequests), noticeContent())
        }

    @Test
    fun aMoveIsNotSentAgainAfterALibraryFullAnswerEvenWhenTheGameMoved() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            anotherDeviceSets("wishlist")
            backend.intercept = { call ->
                if (call.method == "PATCH") FakeLibraryBackend.error(HttpStatusCode.Conflict, "library_full") else null
            }
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(1, saves().size)
            assertIs<LibraryFailure.LibraryFull>((noticeContent() as LibraryNoticeContent.Failed).failure)
        }

    @Test
    fun aMoveWhoseRequestNeverArrivesIsSentThreeTimesWithTheSameVersionAndThenFails() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val readVersion = backend.versionOf(GAME)
            anotherDeviceSets("wishlist")
            backend.intercept = { call -> if (call.method == "PATCH") throw FakeLibraryBackend.LostAnswer() else null }
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(listOf(etag(readVersion), etag(readVersion), etag(readVersion)), saves().map { it.ifMatch })
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Network), noticeContent())
            assertEquals(GameStanding.OnWishlist, record()?.standing)
        }

    @Test
    fun aMoveWhoseRefusalCannotBeCheckedIsNotSentAgainAndTheNextViewReadsTheGameAgain() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            anotherDeviceSets("wishlist")
            backend.intercept = { call ->
                if (call.method == "GET" && call.path == "v1/me/games/7") {
                    throw FakeLibraryBackend.LostAnswer()
                } else {
                    null
                }
            }
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(1, saves().size, "no second save without knowing where the game stands")
            backend.intercept = { null }
            val asksBefore = asks().size
            repository.readGame(GAME)
            advanceUntilIdle()
            assertEquals(asksBefore + 1, asks().size, "the next view reads the game again")
        }

    @Test
    fun aMoveWhoseAnswerWasLostAfterItArrivedIsNotAFailureAndTheNextMoveNamesTheNewVersion() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val readVersion = backend.versionOf(GAME)
            var applied = false
            backend.intercept = { call ->
                if (call.method == "PATCH" && !applied) {
                    applied = true
                    backend.changedElsewhere(GAME, "playing")
                    throw FakeLibraryBackend.LostAnswer()
                }
                null
            }
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(listOf(etag(readVersion), etag(readVersion)), saves().map { it.ifMatch })
            assertEquals(LibraryNoticeContent.MovedFromWishlist(LibraryStatus.Playing), noticeContent())
            assertTrue(repository.notice.value?.canUndo == true)
            val appliedVersion = backend.versionOf(GAME)
            repository.setStatus(GAME, LibraryStatus.Dropped)
            advanceUntilIdle()
            assertEquals(etag(appliedVersion), saves().last().ifMatch, "the version the check found")
            assertEquals(DROPPED, record()?.standing)
        }

    @Test
    fun aQueuedPickThatMatchesWhatTheServerAlreadyHoldsEndsWithoutAFailure() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            repository.setStatus(GAME, LibraryStatus.Dropped)
            backend.changedElsewhere(GAME, "dropped")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, saves().size)
            assertEquals(DROPPED, record()?.standing)
            assertEquals(LibraryNoticeContent.MovedToStatus(LibraryStatus.Dropped), noticeContent())
        }

    @Test
    fun anUndoQueuedBehindAMoveDoesNotAddBackAGameAnotherDeviceRemoved() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            repository.undo(checkNotNull(repository.notice.value).id)
            backend.removedElsewhere(GAME)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, saves().size, "the game is not added again for a player who changed nothing")
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
            assertEquals(null, backend.statuses[GAME])
        }

    @Test
    fun anUndoOfAMoveIsRefusedWhenAnotherDeviceMovedTheGameSince() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            val moved = checkNotNull(repository.notice.value)
            anotherDeviceSets("completed")
            repository.undo(moved.id)
            advanceUntilIdle()
            assertEquals(2, saves().size)
            assertTheEntryIsStillThere("completed", "the entry the other device completed")
            assertEquals(COMPLETED, record()?.standing)
            assertRefused("the Undo was not carried out")
        }

    @Test
    fun anUndoOfAMoveIsRefusedWithoutASendWhenAReadAlreadyShowsAnotherStatus() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            val moved = checkNotNull(repository.notice.value)
            anotherDeviceSets("completed")
            time += 61.seconds
            repository.readGame(GAME)
            advanceUntilIdle()
            repository.undo(moved.id)
            advanceUntilIdle()
            assertEquals(1, saves().size, "the Undo sent nothing")
            assertTheEntryIsStillThere("completed", "the entry the other device completed")
            assertRefused("the Undo was not carried out")
        }

    @Test
    fun anUndoOfAMoveEndsQuietlyWhenAReadAlreadyShowsTheStatusItWouldRestore() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            val moved = checkNotNull(repository.notice.value)
            backend.changedElsewhere(GAME, "wishlist")
            time += 61.seconds
            repository.readGame(GAME)
            advanceUntilIdle()
            repository.undo(moved.id)
            advanceUntilIdle()
            assertEquals(1, saves().size, "the Undo sent nothing")
            assertEquals(GameStanding.OnWishlist, record()?.standing)
            assertEquals(null, repository.notice.value, "nothing failed")
        }

    @Test
    fun anUndoOfAMoveIsSentAgainWithTheNewVersionWhenAnotherDeviceOnlyEditedTheGame() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            val moved = checkNotNull(repository.notice.value)
            val savedVersion = backend.versionOf(GAME)
            anotherDeviceSets("playing")
            val editedVersion = backend.versionOf(GAME)
            repository.undo(moved.id)
            advanceUntilIdle()
            assertEquals(listOf(etag(savedVersion), etag(editedVersion)), saves().drop(1).map { it.ifMatch })
            assertTheEntryIsStillThere("wishlist", "the notes the other device added")
            assertEquals(GameStanding.OnWishlist, record()?.standing)
        }

    @Test
    fun anUndoOfAMoveOfAGameAnotherDeviceRemovedAddsItBackWithACreatingSave() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            val moved = checkNotNull(repository.notice.value)
            backend.removedElsewhere(GAME)
            repository.undo(moved.id)
            advanceUntilIdle()
            assertEquals("*", saves().last().ifNoneMatch)
            assertEquals("wishlist", backend.statuses[GAME])
        }

    /**
     * The tab shows [game] on the wishlist while another device completes it and a read of the game is on its way.
     * [press] runs after [steps] dispatches, which moves it from before the read lands to after it one step at a time.
     */
    private suspend fun TestScope.pressWhileTheGameIsRead(
        game: Long,
        steps: Int,
        press: () -> Unit,
    ) {
        backend.statuses[game] = "wishlist"
        known(game)
        time += 61.seconds
        val gate = hold("GET v1/me/games/$game")
        scope.launch { repository.readGame(game) }
        runCurrent()
        backend.fields[game] = mutableMapOf("notes" to JsonPrimitive("Sam died"))
        backend.changedElsewhere(game, "completed")
        gate.complete(Unit)
        scope.launch {
            repeat(steps) { yield() }
            press()
        }
        advanceUntilIdle()
        assertEquals("completed", backend.statuses[game], "the Completed game after $steps steps")
        assertEquals("Sam died", backend.fields[game]?.get("notes")?.content, "its notes after $steps steps")
    }

    @Test
    fun aMovePressedWhileTheGameIsReadNeverOverwritesTheStatusTheReadFound() =
        test {
            for (steps in 0..SWEEP_STEPS) {
                val game = FIRST_SWEPT_GAME + steps
                pressWhileTheGameIsRead(game, steps) {
                    val stillOnTheWishlist = record(game)?.standing == GameStanding.OnWishlist
                    if (stillOnTheWishlist) repository.setStatus(game, LibraryStatus.Playing)
                }
            }
        }

    @Test
    fun aWishlistRemovalPressedWhileTheGameIsReadNeverDeletesTheGameAnotherDeviceCompleted() =
        test {
            for (steps in 0..SWEEP_STEPS) {
                pressWhileTheGameIsRead(FIRST_SWEPT_GAME + steps, steps) {
                    repository.removeFromWishlist(FIRST_SWEPT_GAME + steps)
                }
            }
        }

    private companion object {
        const val SWEEP_STEPS = 40
        const val FIRST_SWEPT_GAME = 100L
    }
}
