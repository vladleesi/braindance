// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogRead
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Removals and a game's log: what an Undo brings back when the removal is on its way or another device has been at the
 * game, and what the player is told where a removal made elsewhere drops something they wrote.
 */
class LogRemovalsTest {
    @Test
    fun undoBringsBackAnUnsentLogOverAnotherDevicesCopyThatAPullHasBrought() =
        harnessTest { harness ->
            harness.signInAndSync()
            // All of it within the delay before a change is sent, so that none of it has left the phone.
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            harness.save(5, LibraryEntryChange(notes = text("Mine"), rating = text("love")))
            harness.pass(10.milliseconds)
            val waiting = assertNotNull(harness.pendingEntry(5))
            assertNull(waiting.sentRevision)
            harness.backend.serverSetStatus(5, "paused", mapOf("rating" to text("like")))
            harness.pass(10.milliseconds)
            harness.repository.removeFromCollection(5)
            harness.settle()
            assertNull(harness.pendingEntry(5), "the server never heard of the game")
            harness.repository.refreshNow()
            harness.pass(3.seconds)
            harness.goOffline()

            harness.repository.undo(assertNotNull(harness.repository.notice.value).id)
            harness.settle()

            assertEquals("Mine", harness.log(5).notes)
            assertEquals(waiting.modifiedAt, assertNotNull(harness.pendingEntry(5)).modifiedAt)
            syncNow(harness)
            assertEquals("Mine", harness.serverField(5, "notes"))
            assertEquals("like", harness.serverField(5, "rating"), "the other device wrote it later")
            assertEquals("paused", harness.backend.statusOf(5))
            assertEquals("like" to "Mine", harness.log(5).rating to harness.log(5).notes)
            assertEquals(0, harness.pendingRows().size)
        }

    /** A removal is on its way, the player takes it back, and another device changes the status before it arrives. */
    private suspend fun Harness.removalThatArrivesAfterUndo(): CompletableDeferred<Unit> {
        backend.serverSetStatus(5, "playing", mapOf("notes" to text("Mine"), "rating" to text("love")))
        signInAndSync()
        repository.readGame(5)
        pass(1.minutes)
        backend.requests.clear()
        val removal = hold("POST sync")
        repository.removeFromCollection(5)
        // Long enough for the removal to leave, and short enough for its request not to time out.
        pass(3.seconds)
        repository.undo(assertNotNull(repository.notice.value).id)
        pass(1.seconds)
        backend.serverSetStatus(5, "paused")
        // Later than that change by the clock, which a change of the same millisecond would not be.
        pass(10.milliseconds)
        return removal
    }

    @Test
    fun aRemovalThatArrivesAfterUndoAndAStatusChangeElsewhereDoesNotTakeTheLog() =
        harnessTest { harness ->
            val removal = harness.removalThatArrivesAfterUndo()

            removal.complete(Unit)
            harness.pass(LONG_WAIT)

            assertNull(harness.failure())
            assertEquals("playing", harness.backend.statusOf(5))
            assertEquals("Mine", harness.serverField(5, "notes"))
            assertEquals("love", harness.serverField(5, "rating"))
            assertEquals("Mine", harness.log(5).notes)
            assertEquals(0, harness.pendingRows().size)
            assertEquals(3, harness.backend.count("POST sync"), "the removal, the restore and the restore once more")
        }

    @Test
    fun aRestoredLogIsSentOnceMoreAndNoOftener() =
        harnessTest { harness ->
            val removal = harness.removalThatArrivesAfterUndo()
            harness.backend.outcome = { change ->
                ("rejected" to "status_required").takeIf { change.removed != true }
            }

            removal.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals(3, harness.backend.count("POST sync"))
            assertEquals(LibraryFailure.Other, harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aGameRemovedElsewhereAfterUndoStaysRemoved() =
        harnessTest { harness ->
            harness.playingAndOffline(5, mapOf("notes" to text("Old")))
            harness.repository.removeFromCollection(5)
            harness.pass(1.minutes)
            harness.repository.undo(assertNotNull(harness.repository.notice.value).id)
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.pass(1.minutes)
            // The status is older than the removal and the note is newer, so only the note is refused.
            harness.save(5, LibraryEntryChange(notes = text("Mine")))

            syncNow(harness)

            assertEquals(true, harness.backend.hasTombstone(5))
            assertEquals(LogRead.Gone, harness.logs.read(5))
            assertEquals(LibraryFailure.Other, harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun notesLostToARemovalElsewhereAreSaidSoThoughAStatusBringsTheGameBack() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.pass(1.minutes)
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.settle()

            syncNow(harness)

            assertEquals("completed", harness.backend.statusOf(5))
            assertNull(harness.serverField(5, "notes"))
            assertEquals(LibraryFailure.Other, harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun notesLostToARemovalElsewhereAreSaidSoAlsoWhenTheGameWasAddedThereAgain() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.backend.serverSetStatus(5, "paused")

            syncNow(harness)

            assertNull(harness.serverField(5, "notes"))
            assertEquals(LibraryFailure.Other, harness.failure())
        }

    @Test
    fun notesWrittenAgainWhileTheAnswerIsOnItsWayAreNotCalledLost() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("First")))
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.pass(1.minutes)
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.settle()
            val held = sendAndHold(harness)

            harness.save(5, LibraryEntryChange(notes = text("Second")))
            held.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals("Second", harness.serverField(5, "notes"))
            assertNull(harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aNoteWrittenElsewhereAfterTheGameWasAddedAgainWinsWithoutANotice() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.backend.serverSetStatus(5, "paused", mapOf("notes" to text("Again")))

            syncNow(harness)

            assertEquals("Again", harness.serverField(5, "notes"))
            assertNull(harness.failure())
        }

    @Test
    fun aNewerValueFromAnotherDeviceWinsWithoutANotice() {
        listOf(text("Web"), JsonNull).forEach { later ->
            harnessTest { harness ->
                harness.playingAndOffline(5, mapOf("notes" to text("Old")))
                harness.save(5, LibraryEntryChange(notes = text("Mine")))
                harness.pass(1.minutes)
                harness.backend.serverSetStatus(5, "playing", mapOf("notes" to later))
                harness.pass(1.minutes)
                harness.repository.setStatus(5, LibraryStatus.Completed)
                harness.settle()

                syncNow(harness)

                assertNull(harness.failure(), "$later")
                assertEquals("completed", harness.backend.statusOf(5), "$later")
            }
        }
    }
}
