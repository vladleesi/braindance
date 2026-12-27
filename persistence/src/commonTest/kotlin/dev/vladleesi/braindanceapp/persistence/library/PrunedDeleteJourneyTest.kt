// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * A device that had a game or a list, goes offline and changes it, while the server deletes it elsewhere and prunes
 * the deletion. The old change must not bring it back, and a game the device only added offline must still arrive.
 */
class PrunedDeleteJourneyTest {
    private val listC = "cccccccc-0000-4000-8000-000000000003"

    @Test
    fun anOldEditOfAGameDeletedElsewhereAndPrunedDoesNotBringItBack() =
        harnessTest { harness ->
            harness.backend.tombstoneCap = 2
            listOf(10L, 11L, 12L).forEach { harness.backend.serverSetStatus(it, "backlog") }
            harness.signInAndSync()
            harness.repository.readGame(20)
            harness.pass(1.seconds)
            harness.goOffline()
            // H is made first and never reached the server: a genuine create, older than anything pruned.
            harness.repository.setStatus(20, LibraryStatus.Playing)
            harness.pass(2.seconds)
            harness.repository.setStatus(10, LibraryStatus.Playing)
            harness.pass(5.seconds)
            // Another device removes G and two more: with room for two tombstones, G's is pruned.
            listOf(10L, 11L, 12L).forEach { harness.backend.serverRemove(it) }
            assertTrue(harness.backend.prunedEntryAt != null, "the server pruned a deletion")
            assertEquals(2, harness.backend.tombstones())

            harness.goOnline()
            harness.pass(LONG_WAIT / 10)

            assertEquals(setOf(20L), harness.backend.liveEntries().keys, "G stays removed, H arrived")
            assertNull(harness.entry(10), "G is gone on the device too")
            assertEquals("playing", harness.entry(20)?.status)
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.failure(), "no notice that something failed for a game that is simply gone")
        }

    @Test
    fun anOldRenameOfAListDeletedElsewhereAndPrunedEndsWithTheListGoneNotice() =
        harnessTest { harness ->
            harness.backend.tombstoneCap = 2
            harness.backend.serverCreateList(LIST_A, "A")
            harness.backend.serverCreateList(LIST_B, "B")
            harness.backend.serverCreateList(listC, "C")
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.editList(LIST_A, "Renamed", null)
            harness.pass(5.seconds)
            listOf(LIST_A, LIST_B, listC).forEach { harness.backend.serverDeleteList(it) }
            assertTrue(harness.backend.listsPruned, "the server pruned a list")
            assertEquals(false, harness.backend.listExists(LIST_A))

            harness.goOnline()
            harness.pass(LONG_WAIT / 10)

            assertNull(harness.list(LIST_A), "the list is gone on the device")
            assertEquals(false, harness.backend.listExists(LIST_A), "and it was not made again")
            assertEquals(LibraryFailure.ListGone, harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aListMadeOfflineIsStillCreatedWhenListsWerePruned() =
        harnessTest { harness ->
            harness.backend.tombstoneCap = 2
            harness.backend.serverCreateList(LIST_A, "A")
            harness.backend.serverCreateList(LIST_B, "B")
            harness.backend.serverCreateList(listC, "C")
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.createList("Made offline", null)
            harness.pass(5.seconds)
            listOf(LIST_A, LIST_B, listC).forEach { harness.backend.serverDeleteList(it) }
            assertTrue(harness.backend.listsPruned)

            harness.goOnline()
            harness.pass(LONG_WAIT / 10)

            assertEquals(1, harness.backend.listCount(), "the new list arrived")
            assertNull(harness.failure())
        }
}
