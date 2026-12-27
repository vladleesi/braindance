// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val PLAYING = GameStanding.InCollection(LibraryStatus.Playing)
private val COMPLETED = GameStanding.InCollection(LibraryStatus.Completed)

/**
 * A tab shows a game as it was when it was last read, while another tab or device may have moved it. A removal or a
 * first save from the stale tab must not delete or overwrite what the player kept there: it reads the entry first,
 * names the version it saw, and takes the server's state back when the server says it changed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RemoteLibraryRepositoryStaleTabTest : RepositoryFixture() {
    private val entryRead = "GET v1/me/library/7"
    private val removal = "DELETE v1/me/library/7"

    private fun removals() = backend.requestsLike(removal)

    private fun writes() = backend.seen.filter { it.method != "GET" }.map { it.toString() }

    /** The server holds an entry with the rating and the notes the player gave it. */
    private fun givenNotes() {
        backend.fields[GAME] = mutableMapOf("rating" to JsonPrimitive("great"), "notes" to JsonPrimitive("Sam died"))
    }

    private fun givenAnEntryWithNotes(status: String) {
        backend.statuses[GAME] = status
        givenNotes()
    }

    private fun assertTheEntryIsStillThere(
        status: String,
        message: String,
    ) {
        assertEquals(status, backend.statuses[GAME], message)
        assertEquals("great", backend.fields[GAME]?.get("rating")?.content, "$message: the rating")
        assertEquals("Sam died", backend.fields[GAME]?.get("notes")?.content, "$message: the notes")
    }

    @Test
    fun k1RemovingFromTheWishlistSendsNothingWhenAnotherTabMovedTheGameToTheCollection() =
        test {
            givenAnEntryWithNotes("wishlist")
            known()
            backend.changedElsewhere(GAME, "playing")
            val addedAt = backend.shelfAddedAt[GAME]
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals(), "no DELETE for a game that is no longer on the wishlist")
            assertTheEntryIsStillThere("playing", "the server's entry")
            assertEquals(addedAt, backend.shelfAddedAt[GAME], "the date it was added")
            assertEquals(PLAYING, record()?.standing, "the tab shows what the server holds")
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Other), noticeContent())
            assertFalse(repository.notice.value?.canUndo == true, "a refused removal has nothing to take back")
        }

    @Test
    fun k2TheRemovalNamesTheVersionItReadSoAChangeInBetweenIsRefused() =
        test {
            givenAnEntryWithNotes("wishlist")
            known()
            val gate = CompletableDeferred<Unit>()
            backend.gates[removal] = gate
            repository.removeFromWishlist(GAME)
            runCurrent()
            assertEquals(1, removals().size, "the DELETE is on its way and held")
            val readVersion = backend.versionOf(GAME)
            backend.changedElsewhere(GAME, "playing")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals("\"$readVersion\"", removals().single().ifMatch, "the version the read gave")
            assertTheEntryIsStillThere("playing", "the entry another tab changed in between")
            assertEquals(PLAYING, record()?.standing, "the tab asked the server again and shows the answer")
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Other), noticeContent())
            assertFalse(repository.notice.value?.canUndo == true)
        }

    @Test
    fun k3AnUndoThatWaitsBehindARefusedRemovalNeverOverwritesTheCollection() =
        test {
            givenAnEntryWithNotes("wishlist")
            known()
            val gate = CompletableDeferred<Unit>()
            backend.gates[entryRead] = gate
            repository.removeFromWishlist(GAME)
            runCurrent()
            val removedNotice = checkNotNull(repository.notice.value)
            backend.changedElsewhere(GAME, "playing")
            repository.undo(removedNotice.id)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<String>(), writes(), "the waiting wishlist save is dropped with the removal")
            assertTheEntryIsStillThere("playing", "the entry after the waiting Undo")
            assertEquals(PLAYING, record()?.standing)
            repository.undo(removedNotice.id)
            advanceUntilIdle()
            assertEquals(emptyList<String>(), writes(), "the old notice is inert after the refusal")
            assertTheEntryIsStillThere("playing", "the entry after Undo on the old notice")
        }

    @Test
    fun k4ARemovalAfterThisTabsOwnWishlistSaveStillReadsTheEntryFirst() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            backend.changedElsewhere(GAME, "playing")
            givenNotes()
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals(), "the fields this tab saved do not stand in for a read")
            assertTheEntryIsStillThere("playing", "the entry after the second press")
            assertTrue(backend.requestsLike(entryRead).isNotEmpty(), "the entry was read")
        }

    @Test
    fun k4UndoingTheWishlistAddAfterAnotherTabMovedTheGameKeepsTheEntry() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            val added = checkNotNull(repository.notice.value)
            backend.changedElsewhere(GAME, "completed")
            givenNotes()
            repository.undo(added.id)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertTheEntryIsStillThere("completed", "the entry after Undo")
            assertEquals(COMPLETED, record()?.standing)
        }

    @Test
    fun k5ARemovalWhoseAnswerWasLostAfterItArrivedStaysRemovedWithoutAFailure() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            var applied = false
            backend.intercept = { call ->
                if (call.method == "DELETE" && !applied) {
                    applied = true
                    backend.statuses.remove(GAME)
                    throw FakeLibraryBackend.LostAnswer()
                }
                null
            }
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()
            assertNull(backend.statuses[GAME])
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
            assertEquals(LibraryNoticeContent.RemovedFromWishlist, noticeContent(), "nothing failed")
        }

    @Test
    fun k5ARemovalWhoseRequestNeverArrivedPutsTheWishlistBackAndSaysSo() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            backend.intercept = { call -> if (call.method == "DELETE") throw FakeLibraryBackend.LostAnswer() else null }
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()
            assertEquals("wishlist", backend.statuses[GAME])
            assertEquals(GameStanding.OnWishlist, record()?.standing)
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Network), noticeContent())
            assertFalse(repository.notice.value?.canUndo == true)
        }

    @Test
    fun k6ARemovalWaitingOnItsReadSendsNothingForTheNextAccount() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val gate = CompletableDeferred<Unit>()
            backend.gates[entryRead] = gate
            repository.removeFromWishlist(GAME)
            runCurrent()
            val removedNotice = checkNotNull(repository.notice.value)
            repository.sessionEnded()
            session.value = AuthState.SignedIn("bob")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals(), "no DELETE under the next account")
            assertNull(repository.notice.value, "no notice crosses to the next account")
            repository.undo(removedNotice.id)
            advanceUntilIdle()
            assertEquals(emptyList<String>(), writes(), "the old notice is inert")
            assertEquals("wishlist", backend.statuses[GAME])
        }

    @Test
    fun k7PressesWhileARemovalIsHeldSendOneDeleteAndEndOnTheLastPress() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            val gate = CompletableDeferred<Unit>()
            backend.gates[removal] = gate
            repository.removeFromWishlist(GAME)
            runCurrent()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            repository.removeFromWishlist(GAME)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            runCurrent()
            assertEquals(1, removals().size, "one request at a time while the first is held")
            assertEquals(emptyList<Seen>(), backend.requestsLike("PATCH"), "nothing else is sent meanwhile")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, removals().size)
            assertEquals(1, backend.requestsLike("PATCH").size, "the last press is one save")
            assertEquals("wishlist", backend.statuses[GAME])
            assertEquals(GameStanding.OnWishlist, record()?.standing)
        }

    @Test
    fun k8AWishlistSaveForAGameShownOutOfTheLibraryNeverOverwritesAnEntryAddedElsewhere() =
        test {
            known()
            backend.changedElsewhere(GAME, "completed")
            givenNotes()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            assertEquals("*", backend.requestsLike("PATCH").single().ifNoneMatch, "the save may only create")
            assertTheEntryIsStillThere("completed", "the entry another tab added")
            assertEquals(COMPLETED, record()?.standing, "the tab shows what the server holds")
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Other), noticeContent())
            assertFalse(repository.notice.value?.canUndo == true, "a Undo would delete the collection entry")
        }

    @Test
    fun k8ACreatingSaveThatArrivedBeforeItsAnswerWasLostCountsAsArrived() =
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
            advanceUntilIdle()
            assertEquals(GameStanding.OnWishlist, record()?.standing)
            assertEquals(LibraryNoticeContent.AddedToWishlist, noticeContent(), "the retry's 412 is not a failure")
        }

    @Test
    fun theFirstSaveOfAKnownMissingGameMayOnlyCreateAndLaterSavesMayNot() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            val saves = backend.requestsLike("PATCH")
            assertEquals(listOf("*", null), saves.map { it.ifNoneMatch })
            assertNotNull(backend.statuses[GAME])
        }
}
