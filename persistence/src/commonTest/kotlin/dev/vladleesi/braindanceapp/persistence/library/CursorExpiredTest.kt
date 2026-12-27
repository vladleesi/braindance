// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CursorExpiredTest {
    @Test
    fun anExpiredCursorStartsAFullResyncThatKeepsPendingChangesAndSweepsWhatIsGone() =
        harnessTest { harness ->
            (1L..100L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.signInAndSync()
            assertEquals(1, harness.syncState().generation)
            // A change the server keeps putting off stays pending through the resync.
            harness.backend.outcome = { if (it.igdbGameId == 9999L) "deferred" to null else null }
            harness.repository.readGame(9999)
            harness.repository.setStatus(9999, LibraryStatus.Playing)
            harness.pass(LONG_WAIT / 20)
            assertNotNull(harness.pendingEntry(9999))
            // Game 3 is removed on the server, and the cursor this device holds falls below what the server keeps.
            (101L..1100L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.backend.serverRemove(3)
            // Old removals were pruned, so a device that last synced at change 100 must start over.
            harness.backend.floor = 200

            harness.repository.refreshNow()
            harness.settle()

            val state = harness.syncState()
            assertEquals(2, state.generation)
            assertEquals(false, state.resyncing)
            assertNull(harness.entry(3), "not seen by the resync, so swept")
            assertNotNull(harness.entry(4))
            assertNotNull(harness.entry(9999), "a pending change survives the sweep")
            assertNotNull(harness.pendingEntry(9999))
        }

    @Test
    fun aResyncThatIsInterruptedResumesWithTheSameGeneration() =
        harnessTest { harness ->
            (1L..100L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.signInAndSync()
            (101L..1100L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.backend.serverRemove(3)
            // Old removals were pruned, so a device that last synced at change 100 must start over.
            harness.backend.floor = 200
            val base = harness.backend.count("GET changes")
            // The 410, then the first page of the resync, then the connection drops.
            harness.backend.script =
                { route, index -> if (route == "GET changes" && index >= base + 3) Scripted.Unreachable else null }

            harness.repository.refreshNow()
            harness.settle()

            var state = harness.syncState()
            assertEquals(2, state.generation)
            assertTrue(state.resyncing)
            assertEquals(501L, harness.backend.positionOf(state.cursor), "the cursor of the last page that applied")
            assertNotNull(harness.entry(3), "nothing is swept before the resync ends")

            harness.goOnline()
            harness.pass(LONG_WAIT / 4)

            state = harness.syncState()
            assertEquals(2, state.generation, "the interrupted resync continued, it did not start another")
            assertEquals(false, state.resyncing)
            assertNull(harness.entry(3))
        }

    @Test
    fun anInvalidCursorAnswerAlsoStartsAResync() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            val base = harness.backend.count("GET changes")
            harness.backend.script =
                { route, index ->
                    if (route == "GET changes" &&
                        index == base + 1
                    ) {
                        Scripted.Status(400, "invalid_cursor")
                    } else {
                        null
                    }
                }

            harness.repository.refreshNow()
            harness.settle()

            assertEquals(2, harness.syncState().generation)
            assertEquals(false, harness.syncState().resyncing)
        }
}
