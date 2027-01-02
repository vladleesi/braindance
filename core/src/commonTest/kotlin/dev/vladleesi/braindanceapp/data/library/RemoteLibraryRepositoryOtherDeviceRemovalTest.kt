// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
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

private val PLAYING = GameStanding.InCollection(LibraryStatus.Playing)
private val COMPLETED = GameStanding.InCollection(LibraryStatus.Completed)

/**
 * A tab removes a game, or takes a removal or an add back, while another device has changed the game. A removal reads
 * the entry, deletes only what the tab showed and names the version it read. An Undo restores what the tab removed and
 * never overwrites what another device put there.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RemoteLibraryRepositoryOtherDeviceRemovalTest : OtherDeviceFixture() {
    private val wishlistPage = ShelfRequest(wishlist = true, status = null, sort = LibrarySort.Added, null, null)

    @Test
    fun aCollectionRemovalOfAGameAnotherDeviceCompletedDeletesNothing() =
        test {
            backend.statuses[GAME] = "playing"
            known()
            anotherDeviceSets("completed")
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals(), "no DELETE for a game the tab showed with another status")
            assertTheEntryIsStillThere("completed", "the entry the other device completed")
            assertEquals(COMPLETED, record()?.standing, "the tab shows what the server holds")
            assertRefused("the removal was not carried out")
        }

    @Test
    fun aRemovalOfAnEntryAnotherDeviceEditedWithTheSameStatusDeletesTheVersionItRead() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            anotherDeviceSets("wishlist")
            val editedVersion = backend.versionOf(GAME)
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()
            assertEquals(etag(editedVersion), removals().single().ifMatch, "the version the read gave")
            assertNull(backend.statuses[GAME])
            assertEquals(LibraryNoticeContent.RemovedFromWishlist, noticeContent())
            assertTrue(repository.notice.value?.canUndo == true)
        }

    @Test
    fun aRemovalOfAnEntryAnotherDeviceAlreadyRemovedSendsNoDeleteAndStillOffersUndo() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            backend.removedElsewhere(GAME)
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
            assertEquals(LibraryNoticeContent.RemovedFromWishlist, noticeContent())
            assertTrue(repository.notice.value?.canUndo == true)
        }

    @Test
    fun anUndoOfACollectionRemovalRestoresTheNotesAnotherDeviceAddedAfterThisTabSavedTheGame() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            anotherDeviceSets("playing")
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            assertNull(backend.statuses[GAME], "the game is removed")
            repository.undo(checkNotNull(repository.notice.value).id)
            advanceUntilIdle()
            assertTheEntryIsStillThere("playing", "the restored entry")
        }

    @Test
    fun anUndoOfACollectionRemovalRestoresNoFieldsAnEarlierRemovalHeldWhenTheGameWasGoneTheSecondTime() =
        test {
            backend.statuses[GAME] = "playing"
            givenNotes()
            known()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            repository.undo(checkNotNull(repository.notice.value).id)
            advanceUntilIdle()
            assertTheEntryIsStillThere("playing", "the entry after the first Undo")
            backend.removedElsewhere(GAME)
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            repository.undo(checkNotNull(repository.notice.value).id)
            advanceUntilIdle()
            val restoring = saves().last().body
            assertEquals(setOf("status"), restoring?.keys, "only the status: nothing was left to restore")
        }

    @Test
    fun aRemovalUndoneBeforeItIsSentBringsBackNoFieldsOfAnEarlierRemoval() =
        test {
            backend.statuses[GAME] = "playing"
            givenNotes()
            known()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            repository.undo(checkNotNull(repository.notice.value).id)
            advanceUntilIdle()
            assertTheEntryIsStillThere("playing", "the entry after the first Undo")

            removeAndUndoBehindAChangeAfterAnotherDeviceRemoved()
        }

    @Test
    fun aRemovalUndoneBeforeItIsSentBringsBackNoFieldsOfAGameAddedAgainSince() =
        test {
            backend.statuses[GAME] = "playing"
            givenNotes()
            known()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()

            removeAndUndoBehindAChangeAfterAnotherDeviceRemoved()
        }

    /** Neither the removal nor its Undo is sent before the change on its way answers. */
    private fun TestScope.removeAndUndoBehindAChangeAfterAnotherDeviceRemoved() {
        val savedBefore = saves().size
        backend.removedElsewhere(GAME)
        val gate = hold(savePrefix)
        repository.setStatus(GAME, LibraryStatus.Completed)
        runCurrent()
        repository.removeFromCollection(GAME)
        runCurrent()
        repository.undo(checkNotNull(repository.notice.value).id)
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()

        val later = saves().drop(savedBefore).map { it.body?.keys.orEmpty() }
        assertTrue(later.size > 1, "the game was saved again after the change: $later")
        assertEquals(emptyList(), later.filterNot { it == setOf("status") }, "only the status: $later")
    }

    @Test
    fun anUndoOfARemovalKeepsTheEntryAnotherDeviceAddedWithTheSameStatusAndItsNotes() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()
            val removed = checkNotNull(repository.notice.value)
            anotherDeviceSets("wishlist")
            repository.undo(removed.id)
            advanceUntilIdle()
            assertEquals("*", saves().single().ifNoneMatch, "the restoring save may only create")
            assertTheEntryIsStillThere("wishlist", "the entry the other device added")
            assertEquals(GameStanding.OnWishlist, record()?.standing)
            assertNull(repository.notice.value, "nothing failed")
        }

    @Test
    fun anUndoOfARemovalIsRefusedWhenAnotherDeviceAddedTheGameWithAnotherStatus() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()
            val removed = checkNotNull(repository.notice.value)
            anotherDeviceSets("completed")
            repository.undo(removed.id)
            advanceUntilIdle()
            assertTheEntryIsStillThere("completed", "the entry the other device added")
            assertEquals(COMPLETED, record()?.standing)
            assertRefused("the Undo was not carried out")
        }

    @Test
    fun anUndoOfAnAddEndsQuietlyWhenAReadShowsTheGameAlreadyGone() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            val added = checkNotNull(repository.notice.value)
            backend.removedElsewhere(GAME)
            time += 61.seconds
            repository.readGame(GAME)
            advanceUntilIdle()
            repository.undo(added.id)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertEquals(1, saves().size, "the Undo sent nothing")
            assertNull(repository.notice.value, "nothing failed")
        }

    @Test
    fun anUndoOfAnAddWhoseEntryIsGoneSendsNoDelete() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            advanceUntilIdle()
            val added = checkNotNull(repository.notice.value)
            backend.removedElsewhere(GAME)
            repository.undo(added.id)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals())
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
            assertNull(repository.notice.value, "nothing failed")
        }

    @Test
    fun aPressOnAGameAPageShowedOnTheWishlistNeverOverwritesAGameTheServerHoldsAsCompleted() =
        test {
            backend.statuses[GAME] = "wishlist"
            repository.shelf(wishlistPage)
            backend.changedElsewhere(GAME, "completed")
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), entryWrites(), "nothing is sent over a game the page showed otherwise")
            assertEquals(COMPLETED, record()?.standing)
            assertRefused("the move was not saved")
        }

    @Test
    fun aRemovalPressedOnAGameAPageShowedAsPlayingNeverDeletesAGameTheServerHoldsAsCompleted() =
        test {
            backend.statuses[GAME] = "playing"
            repository.shelf(ShelfRequest(wishlist = false, status = null, sort = LibrarySort.Added, null, null))
            backend.changedElsewhere(GAME, "completed")
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), entryWrites())
            assertEquals(COMPLETED, record()?.standing)
            assertRefused("the removal was not carried out")
        }

    @Test
    fun aWishlistRemovalPressedOnAGameAPageShowedOnTheWishlistIsNotDroppedWhenTheServerHoldsItCompleted() =
        test {
            backend.statuses[GAME] = "wishlist"
            repository.shelf(wishlistPage)
            backend.changedElsewhere(GAME, "completed")
            repository.removeFromWishlist(GAME)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), entryWrites())
            assertEquals(COMPLETED, record()?.standing)
            assertRefused("the removal was not carried out")
        }

    @Test
    fun aCollectionRemovalPressedOnAGameAPageShowedAsPlayingIsNotDroppedWhenTheServerHoldsItOnTheWishlist() =
        test {
            backend.statuses[GAME] = "playing"
            repository.shelf(ShelfRequest(wishlist = false, status = null, sort = LibrarySort.Added, null, null))
            backend.changedElsewhere(GAME, "wishlist")
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), entryWrites())
            assertEquals(GameStanding.OnWishlist, record()?.standing)
            assertRefused("the removal was not carried out")
        }

    @Test
    fun aRemovalPressedOnAGameAPageShowedAsPlayingEndsQuietlyWhenTheGameIsGone() =
        test {
            backend.statuses[GAME] = "playing"
            repository.shelf(ShelfRequest(wishlist = false, status = null, sort = LibrarySort.Added, null, null))
            backend.removedElsewhere(GAME)
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), entryWrites())
            assertNull(repository.notice.value, "the game is already gone")
        }

    @Test
    fun severalPressesAndATickBehindOneReadAreRefusedTogetherButTheTickStillWorks() =
        test {
            backend.statuses[GAME] = "wishlist"
            repository.refreshSummary()
            val listId = repository.createList("Co-op", null)
            advanceUntilIdle()
            repository.shelf(wishlistPage)
            backend.changedElsewhere(GAME, "completed")
            val gate = hold(askPrefix)
            repository.setOnList(listId, GAME, true)
            repository.setStatus(GAME, LibraryStatus.Playing)
            repository.setStatus(GAME, LibraryStatus.Dropped)
            runCurrent()
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), entryWrites(), "no write to the entry")
            assertEquals<Set<Long>?>(setOf(GAME), backend.members[listId], "the tick was sent")
            assertEquals(COMPLETED, record()?.standing)
            assertRefused("the picks were not saved")
        }

    @Test
    fun severalPressesBehindOneReadSendOnlyTheLastWhenThePageAndTheServerAgree() =
        test {
            backend.statuses[GAME] = "wishlist"
            repository.shelf(wishlistPage)
            val gate = hold(askPrefix)
            repository.setStatus(GAME, LibraryStatus.Playing)
            repository.setStatus(GAME, LibraryStatus.Dropped)
            runCurrent()
            gate.complete(Unit)
            advanceUntilIdle()
            val save = saves().single()
            assertEquals("dropped", save.sentStatus())
            assertTrue(save.ifMatch != null, "the save names the version the read gave")
            assertEquals(GameStanding.InCollection(LibraryStatus.Dropped), record()?.standing)
        }

    @Test
    fun aPressForTheStatusTheServerAlreadyHoldsIsNotAFailureWhenThePageShowedTheGameOutOfTheLibrary() =
        test {
            backend.statuses[GAME] = "playing"
            repository.refreshSummary()
            val listId = repository.createList("Co-op", null)
            advanceUntilIdle()
            backend.members.getOrPut(listId) { mutableSetOf() } += GAME
            repository.listGames(ListRequest(listId, LibrarySort.Added, null, null))
            val gate = hold(askPrefix)
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), entryWrites())
            assertEquals(PLAYING, record()?.standing)
            assertNull(repository.notice.value, "the wish already holds")
        }

    @Test
    fun aSessionEndWhileTheCheckAfterARefusedSaveIsHeldSendsNothingMore() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            anotherDeviceSets("wishlist")
            val gate = hold(askPrefix)
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            assertEquals(1, saves().size, "the save was refused and the check is held")
            repository.sessionEnded()
            session.value = AuthState.SignedIn("bob")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, saves().size, "no second save for the next account")
        }

    @Test
    fun anAccountChangeWhileTheCheckAfterARefusedSaveIsHeldSendsNothingMore() =
        test {
            val silent = UnnotifiedSession(AuthState.SignedIn("ann"))
            val own =
                RemoteLibraryRepository(
                    backend.remote,
                    silent,
                    endSession = {},
                    scope = scope,
                    timeSource = time,
                    analytics = noAnalytics,
                )
            backend.statuses[GAME] = "wishlist"
            own.readGame(GAME)
            advanceUntilIdle()
            anotherDeviceSets("wishlist")
            val gate = hold(askPrefix)
            own.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            assertEquals(1, saves().size, "the save was refused and the check is held")
            silent.current = AuthState.SignedIn("bob")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, saves().size, "no second save for the next account")
            val shown = own.memory.value.games[GAME]
            assertEquals(GameStanding.OnWishlist, shown?.standing, "the late answer of the old account is dropped")
            own.close()
        }

    @Test
    fun anAccountChangeWhileTheEntryOfARemovalIsBeingReadSendsNoDelete() =
        test {
            val silent = UnnotifiedSession(AuthState.SignedIn("ann"))
            val own =
                RemoteLibraryRepository(
                    backend.remote,
                    silent,
                    endSession = {},
                    scope = scope,
                    timeSource = time,
                    analytics = noAnalytics,
                )
            backend.statuses[GAME] = "wishlist"
            own.readGame(GAME)
            advanceUntilIdle()
            val gate = hold(entryPrefix)
            own.removeFromWishlist(GAME)
            runCurrent()
            silent.current = AuthState.SignedIn("bob")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), removals(), "no DELETE under the next account")
            assertEquals("wishlist", backend.statuses[GAME])
            own.close()
        }

    @Test
    fun anAccountChangeWhileTheCheckBeforeAMoveIsHeldSendsNoSave() =
        test {
            val silent = UnnotifiedSession(AuthState.SignedIn("ann"))
            val own =
                RemoteLibraryRepository(
                    backend.remote,
                    silent,
                    endSession = {},
                    scope = scope,
                    timeSource = time,
                    analytics = noAnalytics,
                )
            backend.statuses[GAME] = "wishlist"
            own.readGame(GAME)
            advanceUntilIdle()
            backend.changedElsewhere(GAME, "playing")
            own.shelf(ShelfRequest(wishlist = false, status = null, sort = LibrarySort.Added, null, null))
            val gate = hold(askPrefix)
            own.setStatus(GAME, LibraryStatus.Dropped)
            runCurrent()
            silent.current = AuthState.SignedIn("bob")
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(emptyList<Seen>(), saves(), "no save under the next account")
            assertFalse(sessionEndedCalls > 0, "the check of an old account ends nobody's session")
            own.close()
        }
}
