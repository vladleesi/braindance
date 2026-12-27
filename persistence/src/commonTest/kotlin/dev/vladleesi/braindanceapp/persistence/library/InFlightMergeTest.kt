// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryLimits
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * The player acts again while a request for the same thing is in flight. The answer to the first request must not
 * undo or hide the newer intent: a rejection with a newer change merged keeps the row without a notice or a revert,
 * and a list deleted while its create was in flight is still deleted on the server (decision S2, S6).
 */
class InFlightMergeTest {
    @Test
    fun aListDeletedWhileItsCreateIsInFlightIsStillDeletedOnTheServer() =
        harnessTest { harness ->
            harness.signInAndSync()
            val held = harness.hold("POST sync", 1)
            val id = harness.repository.createList("Probe", null)
            harness.pass(8.seconds)
            assertEquals(1, harness.backend.count("POST sync"), "the create is in flight")

            harness.repository.deleteList(id)
            harness.settle()
            held.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals(2, harness.backend.count("POST sync"), "the delete went in a second request")
            assertEquals(
                true,
                harness.backend.received
                    .last()
                    .removed,
            )
            assertFalse(harness.backend.listExists(id), "the player's delete reached the server")
            assertNull(harness.list(id))
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.failure())
        }

    @Test
    fun aListDeletedWhileItsRenameIsInFlightKeepsTheDeleteHiddenUntilItIsSent() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "A")
            harness.signInAndSync()
            val first = harness.hold("POST sync", 1)
            val second = harness.hold("POST sync", 2)
            harness.repository.editList(LIST_A, "B", null)
            harness.pass(8.seconds)
            harness.repository.deleteList(LIST_A)
            harness.settle()
            first.complete(Unit)
            harness.pass(3.seconds)

            assertEquals(2, harness.backend.count("POST sync"), "the delete is the second request, held")
            val row = assertNotNull(harness.list(LIST_A), "the list is hidden, not gone")
            assertFalse(row.present)
            assertEquals("B", row.serverName, "the rename the server took is the shadow")
            val change = assertNotNull(harness.pendingFor(KIND_LIST, LIST_A))
            assertTrue(change.removed)
            assertEquals(change.revision, change.sentRevision, "it is the second request, held")

            second.complete(Unit)
            harness.pass(LONG_WAIT / 20)
            assertFalse(harness.backend.listExists(LIST_A))
            assertNull(harness.list(LIST_A))
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.failure())
        }

    @Test
    fun aRejectedStatusChangeKeepsTheRemovalMergedAfterItWasSent() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(5, "playing")
            harness.signInAndSync()
            harness.repository.readGame(5)
            val first = harness.hold("POST sync", 1)
            val second = harness.hold("POST sync", 2)
            harness.backend.outcome = { if (it.removed != true) "rejected" to "invalid_dates" else null }
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.pass(8.seconds)
            harness.repository.removeFromCollection(5)
            harness.settle()
            first.complete(Unit)
            harness.pass(3.seconds)

            assertNull(harness.failure(), "no notice for a rejection the player has already moved past")
            val kept = assertNotNull(harness.pendingEntry(5), "the removal is kept")
            assertEquals(2, kept.revision)
            assertEquals(kept.revision, kept.sentRevision, "it is the second request, held")
            assertNull(harness.entry(5)?.status, "and it is not reverted to the server's status")

            second.complete(Unit)
            harness.pass(LONG_WAIT / 20)
            assertEquals(
                true,
                harness.backend.received
                    .last()
                    .removed,
                "the second request carries the removal",
            )
            assertTrue(5L !in harness.backend.liveEntries())
            assertNull(harness.entry(5))
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.failure())
        }

    @Test
    fun aNewerStatusSurvivesALibraryFullRejectionOfTheOlderOne() =
        harnessTest { harness ->
            harness.backend.limits = LibraryLimits(games = 2, lists = 50, gamesPerList = 1000, listGamesTotal = 5000)
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.backend.serverSetStatus(2, "playing")
            harness.repository.readGame(5)
            val held = harness.holdAfterApply("POST sync", 1)
            val second = harness.hold("POST sync", 2)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(8.seconds)
            // The server computed library_full. While its answer is held, room appears and the player changes their
            // mind.
            harness.backend.serverRemove(2)
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.settle()
            held.complete(Unit)
            harness.pass(3.seconds)

            assertNull(harness.failure(), "no notice after the first answer")
            assertEquals(2, harness.backend.count("POST sync"), "the newer status went in the same run")

            second.complete(Unit)
            harness.pass(LONG_WAIT / 20)
            assertEquals(mapOf(1L to "playing", 5L to "completed"), harness.backend.liveEntries())
            assertEquals("completed", harness.entry(5)?.status)
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.failure())
            assertTrue(harness.backend.count("GET overview") >= 2, "the caps are asked for again in the run")
        }

    @Test
    fun aGameNotAddableThatThePlayerRemovedAgainEndsWithoutANotice() =
        harnessTest { harness ->
            harness.backend.unknownGames += UNKNOWN_GAME
            harness.signInAndSync()
            harness.repository.readGame(UNKNOWN_GAME)
            val held = harness.holdAfterApply("POST sync", 1)
            harness.repository.setStatus(UNKNOWN_GAME, LibraryStatus.Playing)
            harness.pass(8.seconds)
            harness.repository.removeFromCollection(UNKNOWN_GAME)
            harness.settle()
            held.complete(Unit)
            harness.pass(LONG_WAIT / 20)

            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.entry(UNKNOWN_GAME))
            assertNull(harness.failure())
        }

    @Test
    fun aGameTakenOffAListAgainEndsWithoutANoticeWhenItsAddWasRefusedAsFull() =
        harnessTest { harness ->
            harness.backend.limits = LibraryLimits(games = 5000, lists = 50, gamesPerList = 1, listGamesTotal = 5000)
            harness.backend.serverCreateList(LIST_A, "L")
            harness.signInAndSync()
            harness.repository.readGame(5)
            // Another device fills the list after this one last looked.
            harness.backend.serverAddToList(LIST_A, 1)
            val held = harness.holdAfterApply("POST sync", 1)
            harness.repository.setOnList(LIST_A, 5, true)
            harness.pass(8.seconds)
            harness.repository.setOnList(LIST_A, 5, false)
            harness.settle()
            held.complete(Unit)
            harness.pass(LONG_WAIT / 20)

            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.item(LIST_A, 5))
            assertNull(harness.failure())
            assertTrue(harness.backend.count("GET overview") >= 2, "a cap rejection still refreshes the caps")
        }

    @Test
    fun aListDeletedAfterItsCreateWasRefusedAtTheLimitEndsWithoutANotice() =
        harnessTest { harness ->
            harness.backend.limits = LibraryLimits(games = 5000, lists = 1, gamesPerList = 1000, listGamesTotal = 5000)
            harness.signInAndSync()
            // Another device made the only list the account may have, after this one last looked.
            harness.backend.serverCreateList(LIST_A, "Theirs")
            val held = harness.holdAfterApply("POST sync", 1)
            val id = harness.repository.createList("Mine", null)
            harness.pass(8.seconds)
            harness.repository.deleteList(id)
            harness.settle()
            held.complete(Unit)
            harness.pass(LONG_WAIT / 20)

            assertEquals(1, harness.backend.count("POST sync"), "there is nothing left to send")
            assertNull(harness.list(id))
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.failure(), "the player deleted it themselves")
        }

    @Test
    fun aNewerStatusSurvivesAWholeRequestRefusalOfTheOlderOne() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            val first = harness.hold("POST sync", 1)
            harness.backend.script =
                { route, index ->
                    if (route == "POST sync" &&
                        index == 1
                    ) {
                        Scripted.Status(400, "invalid_modified_at")
                    } else {
                        null
                    }
                }
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(8.seconds)
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.settle()
            first.complete(Unit)
            harness.pass(LONG_WAIT / 20)

            assertEquals(2, harness.backend.count("POST sync"), "the newer status went in the same run")
            assertEquals(mapOf(5L to "completed"), harness.backend.liveEntries())
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.failure())
        }

    private companion object {
        const val UNKNOWN_GAME = 900_001L
    }
}
