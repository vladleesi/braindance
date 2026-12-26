// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * A tab shows a game that is not in the library while another device has added it. The tab's add must keep their
 * entry, and its Undo must never delete what this tab did not add.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RemoteLibraryRepositoryOtherDeviceAddTest : OtherDeviceFixture() {
    private suspend fun TestScope.theAddIsKeptAndItsUndoWithdrawn(
        status: LibraryStatus,
        apiName: String,
        content: LibraryNoticeContent,
    ) {
        known()
        anotherDeviceSets(apiName)
        repository.setStatus(GAME, status)
        val pressed = checkNotNull(repository.notice.value)
        assertTrue(pressed.canUndo, "until the server answers, the add looks like the player's")
        advanceUntilIdle()
        val shown = checkNotNull(repository.notice.value)
        assertEquals(content, shown.content, "the notice still says the game was added")
        assertFalse(shown.canUndo, "the entry is not this tab's to delete")
        assertTrue(shown.id > pressed.id, "a new notice, because the toast shows each id once")
        repository.undo(pressed.id)
        repository.undo(shown.id)
        advanceUntilIdle()
        assertEquals(emptyList<Seen>(), removals(), "no DELETE for an entry this tab did not add")
        assertTheEntryIsStillThere(apiName, "the other device's entry")
        assertEquals("*", saves().single().ifNoneMatch, "the add may only create")
        assertEquals(content, noticeContent(), "an Undo of the withdrawn notice does nothing")
    }

    @Test
    fun anAddToTheWishlistThatAnotherDeviceAlreadyMadeKeepsTheirEntryAndWithdrawsItsUndo() =
        test {
            theAddIsKeptAndItsUndoWithdrawn(LibraryStatus.Wishlist, "wishlist", LibraryNoticeContent.AddedToWishlist)
        }

    @Test
    fun anAddToPlayingThatAnotherDeviceAlreadyMadeKeepsTheirEntryAndWithdrawsItsUndo() =
        test {
            theAddIsKeptAndItsUndoWithdrawn(
                LibraryStatus.Playing,
                "playing",
                LibraryNoticeContent.AddedToStatus(LibraryStatus.Playing),
            )
        }

    @Test
    fun anUndoPressedWhileTheAddIsHeldNeverDeletesAnEntryAnotherDeviceMade() =
        test {
            known()
            anotherDeviceSets("wishlist")
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            repository.undo(checkNotNull(repository.notice.value).id)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertTheEntryIsStillThere("wishlist", "the other device's entry")
            assertEquals(GameStanding.OnWishlist, record()?.standing, "the tab shows what the server holds")
            assertRefused("the Undo was not carried out")
        }

    @Test
    fun anUndoPressedWhileTheCheckAfterTheAddIsHeldNeverDeletesAnEntryAnotherDeviceMade() =
        test {
            known()
            anotherDeviceSets("wishlist")
            val gate = hold(askPrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            assertEquals(1, saves().size, "the add was refused and the check is held")
            repository.undo(checkNotNull(repository.notice.value).id)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertTheEntryIsStillThere("wishlist", "the other device's entry")
            assertRefused("the Undo was not carried out")
        }

    @Test
    fun withdrawingTheUndoLeavesTheNoticeOfAnotherGameAlone() =
        test {
            known()
            known(SECOND_GAME)
            anotherDeviceSets("wishlist")
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            repository.setStatus(SECOND_GAME, LibraryStatus.Wishlist)
            val second = checkNotNull(repository.notice.value)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(second, repository.notice.value, "the other game's notice keeps its id and its Undo")
            assertTrue(second.canUndo)
        }

    @Test
    fun withdrawingTheUndoNeverBringsBackANoticeThePlayerDismissed() =
        test {
            known()
            anotherDeviceSets("wishlist")
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            repository.dismiss(checkNotNull(repository.notice.value).id)
            gate.complete(Unit)
            advanceUntilIdle()
            assertNull(repository.notice.value)
        }

    @Test
    fun aWishlistRemovalQueuedBehindAnAddThatAnotherDeviceMadeDeletesNothing() =
        test {
            known()
            anotherDeviceSets("wishlist")
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            repository.removeFromWishlist(GAME)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals(), "the entry is not this tab's to delete")
            assertTheEntryIsStillThere("wishlist", "the other device's entry")
            assertEquals(GameStanding.OnWishlist, record()?.standing)
            assertRefused("the removal was not carried out")
        }

    @Test
    fun aCollectionRemovalQueuedBehindAnAddThatAnotherDeviceMadeDeletesNothing() =
        test {
            known()
            anotherDeviceSets("playing")
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            repository.removeFromCollection(GAME)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals(), "the entry is not this tab's to delete")
            assertTheEntryIsStillThere("playing", "the other device's entry")
            assertRefused("the removal was not carried out")
        }

    @Test
    fun aRemovalQueuedBehindAnAddOfThisTabRemovesTheEntryItAdded() =
        test {
            known()
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            repository.removeFromWishlist(GAME)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, removals().size)
            assertNull(backend.statuses[GAME])
            assertEquals(LibraryNoticeContent.RemovedFromWishlist, noticeContent())
        }

    @Test
    fun undoingTheAddOfThisTabDeletesTheVersionTheSaveReturned() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            val added = checkNotNull(repository.notice.value)
            assertTrue(added.canUndo, "this tab made the entry")
            val saved = backend.versionOf(GAME)
            repository.undo(added.id)
            advanceUntilIdle()
            assertEquals(etag(saved), removals().single().ifMatch)
            assertNull(backend.statuses[GAME])
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
            assertNull(repository.notice.value, "nothing failed")
        }

    @Test
    fun anUndoPressedWhileTheAddIsHeldRemovesTheEntryTheAddMade() =
        test {
            known()
            val saveGate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            repository.undo(checkNotNull(repository.notice.value).id)
            val removalGate = hold(removalPrefix)
            saveGate.complete(Unit)
            runCurrent()
            val saved = backend.versionOf(GAME)
            removalGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, saves().size)
            assertEquals(etag(saved), removals().single().ifMatch, "the version the add returned")
            assertNull(backend.statuses[GAME])
            assertNull(repository.notice.value, "nothing failed")
        }

    @Test
    fun anEntryThatAnotherDeviceEditedAfterThisTabAddedItIsNotDeletedByUndo() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            val added = checkNotNull(repository.notice.value)
            anotherDeviceSets("wishlist")
            repository.undo(added.id)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals(), "the entry has a version this tab did not make")
            assertTheEntryIsStillThere("wishlist", "the edited entry")
            assertRefused("the Undo was not carried out")
        }

    @Test
    fun anEntryThatAnotherDeviceEditedAfterThisTabAddedItIsNotDeletedByUndoAfterAReadShowedIt() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            val added = checkNotNull(repository.notice.value)
            anotherDeviceSets("wishlist")
            time += 61.seconds
            repository.readGame(GAME)
            advanceUntilIdle()
            repository.undo(added.id)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertTheEntryIsStillThere("wishlist", "the edited entry")
        }

    @Test
    fun anEditWhileTheDeleteOfAnUndoIsHeldIsRefusedAndNotSentAgain() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            val added = checkNotNull(repository.notice.value)
            val saved = backend.versionOf(GAME)
            val gate = hold(removalPrefix)
            repository.undo(added.id)
            runCurrent()
            assertEquals(1, removals().size, "the DELETE is on its way and held")
            anotherDeviceSets("wishlist")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(etag(saved)), removals().map { it.ifMatch }, "one DELETE, with the version it read")
            assertTheEntryIsStillThere("wishlist", "the edited entry")
            assertRefused("the Undo was refused by the server")
        }

    @Test
    fun anAddWhoseAnswerWasLostAfterItArrivedOffersNoUndoAndKeepsTheEntry() =
        test {
            known()
            var applied = false
            backend.intercept = { call ->
                if (call.method == "PATCH" && !applied) {
                    applied = true
                    backend.changedElsewhere(GAME, "wishlist")
                    throw FakeLibraryBackend.LostAnswer()
                }
                null
            }
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            val pressed = checkNotNull(repository.notice.value)
            advanceUntilIdle()
            assertEquals(listOf("*", "*"), saves().map { it.ifNoneMatch }, "the save was sent again and refused")
            assertEquals(LibraryNoticeContent.AddedToWishlist, noticeContent(), "the retry's 412 is not a failure")
            assertFalse(repository.notice.value?.canUndo == true, "it cannot be told whose entry this is")
            repository.undo(pressed.id)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertEquals("wishlist", backend.statuses[GAME])
        }

    @Test
    fun theVersionOfAnEntryAnAccountAddedIsNotKeptForTheNextAccount() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            repository.sessionEnded()
            session.value = AuthState.SignedIn("bob")
            // The fake has one account: this stands in for bob's own entry, with the version ann's add made.
            givenNotes()
            var answered = false
            backend.intercept = { call ->
                if (call.method == "GET" && call.path == "v1/me/games/7" && !answered) {
                    answered = true
                    Reply(HttpStatusCode.OK, """{"entry":null,"list_ids":[]}""")
                } else {
                    null
                }
            }
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            val pressed = checkNotNull(repository.notice.value)
            advanceUntilIdle()
            assertFalse(repository.notice.value?.canUndo == true, "bob did not make this entry")
            repository.undo(pressed.id)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertTheEntryIsStillThere("wishlist", "bob's entry")
        }

    @Test
    fun aWishlistRemovalQueuedBehindAnAddWhoseAnswersWereAllLostDeletesNothingOfAnotherDevice() =
        test {
            known()
            anotherDeviceSets("wishlist")
            backend.intercept = { call -> if (call.method == "PATCH") throw FakeLibraryBackend.LostAnswer() else null }
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            repository.removeFromWishlist(GAME)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals(), "the entry is not this tab's to delete")
            assertTheEntryIsStillThere("wishlist", "the other device's entry")
            assertEquals(GameStanding.OnWishlist, record()?.standing)
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Network), noticeContent(), "the answers were lost")
            assertFalse(repository.notice.value?.canUndo == true)
        }

    @Test
    fun anUndoQueuedBehindAnAddWhoseAnswersWereAllLostDeletesNothingOfAnotherDevice() =
        test {
            known()
            anotherDeviceSets("wishlist")
            backend.intercept = { call -> if (call.method == "PATCH") throw FakeLibraryBackend.LostAnswer() else null }
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            repository.undo(checkNotNull(repository.notice.value).id)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals(), "the entry is not this tab's to delete")
            assertTheEntryIsStillThere("wishlist", "the other device's entry")
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Network), noticeContent(), "the answers were lost")
            assertFalse(repository.notice.value?.canUndo == true)
        }

    @Test
    fun aWishlistRemovalQueuedBehindAnAddThatNeverArrivedEndsQuietly() =
        test {
            known()
            backend.intercept = { call -> if (call.method == "PATCH") throw FakeLibraryBackend.LostAnswer() else null }
            val gate = hold(savePrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            repository.removeFromWishlist(GAME)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(LibraryNoticeContent.RemovedFromWishlist, noticeContent(), "nothing failed")
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
        }

    @Test
    fun aWishlistRemovalQueuedBehindARefusedAddEndsQuietlyWhenTheCheckFindsTheGameGone() =
        test {
            known()
            anotherDeviceSets("wishlist")
            val gate = hold(askPrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            assertEquals(1, saves().size, "the add was refused and the check is held")
            repository.removeFromWishlist(GAME)
            backend.removedElsewhere(GAME)
            gate.complete(Unit)
            advanceUntilIdle()
            assertNull(backend.statuses[GAME])
            assertEquals(LibraryNoticeContent.RemovedFromWishlist, noticeContent(), "the player has what they wanted")
        }

    @Test
    fun anUndoQueuedBehindARefusedAddEndsQuietlyWhenTheCheckFindsTheGameGone() =
        test {
            known()
            anotherDeviceSets("wishlist")
            val gate = hold(askPrefix)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            repository.undo(checkNotNull(repository.notice.value).id)
            backend.removedElsewhere(GAME)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertNull(repository.notice.value, "nothing failed")
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
        }

    @Test
    fun anAddAfterAnotherDeviceRemovedAndAddedTheGameAgainOffersNoUndo() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            backend.removedElsewhere(GAME)
            time += 61.seconds
            repository.readGame(GAME)
            advanceUntilIdle()
            anotherDeviceSets("wishlist")
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            val pressed = checkNotNull(repository.notice.value)
            advanceUntilIdle()
            assertFalse(repository.notice.value?.canUndo == true, "the version of the first add is not this entry's")
            repository.undo(pressed.id)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertTheEntryIsStillThere("wishlist", "the other device's entry")
        }
}
