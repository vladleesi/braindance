// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * How a walk of the change feed ends on this device, against the server's rule for when a copy has expired (the walk's
 * own start counts, so pruning removals from before it never restarts it) and its opaque cursors (decisions H1, C1F-10
 * and its malformed-cursor check).
 */
class FeedWalkTest {
    @Test
    fun aFirstSyncOfMoreRowsThanTheServerKeepsRemovalsForFinishesInThreeRequests() =
        harnessTest { harness ->
            (1L..1_100L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.backend.floor = 1_000
            harness.signInAndSync()
            harness.pass(LONG_WAIT / 20)

            val state = harness.syncState()
            assertTrue(state.firstSyncDone)
            assertEquals(1, state.generation)
            assertEquals(3, harness.backend.count("GET changes"))
        }

    @Test
    fun aRemovalMadeDuringTheWalkAndPrunedBeforeItArrivesRestartsItOnce() =
        harnessTest { harness ->
            harness.backend.tombstoneCap = 1
            (1L..600L).forEach { harness.backend.serverSetStatus(it, "playing") }
            val second = harness.hold("GET changes", 2)
            harness.signIn()
            harness.pass(3.seconds)
            assertEquals(2, harness.backend.count("GET changes"), "page 2 is held")
            // Another device removes a game page 1 delivered, and then another, which prunes the first removal.
            harness.backend.serverRemove(10)
            harness.backend.serverRemove(11)
            second.complete(Unit)
            harness.pass(LONG_WAIT / 20)

            val state = harness.syncState()
            assertTrue(state.firstSyncDone)
            assertEquals(2, state.generation, "one restart")
            assertNull(harness.entry(10))
            assertNull(harness.entry(11))
            assertEquals(598, harness.inspect { db, _, _ -> db.entries().countOnShelves() })
        }

    @Test
    fun aStoredCursorThatIsNotOneTheServerGaveStartsOneResync() =
        harnessTest { harness ->
            (1L..5L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.signInAndSync()
            harness.inspect {
                db,
                _,
                _,
                ->
                db.syncState().upsert(checkNotNull(db.syncState().get()).copy(cursor = "12"))
            }
            val before = harness.backend.count("GET changes")

            harness.repository.refreshNow()
            harness.pass(30.seconds)

            val state = harness.syncState()
            assertEquals(2, state.generation)
            assertEquals(false, state.resyncing)
            assertEquals(2, harness.backend.count("GET changes") - before, "the refused cursor, then the new walk")
        }

    @Test
    fun aWalkThatIsStoppedAfterItsFirstPageResumesWithoutExpiring() =
        harnessTest { harness ->
            (1L..1_100L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.backend.floor = 1_000
            // The client retries a read that fails to connect, so every read from the second on fails.
            harness.backend.script =
                { route, index -> if (route == "GET changes" && index >= 2) Scripted.Unreachable else null }
            harness.signIn()
            harness.pass(3.seconds)
            assertEquals(false, harness.syncState().firstSyncDone)

            harness.stop()
            harness.goOnline()
            harness.start()
            harness.signIn()
            harness.pass(LONG_WAIT / 20)

            val state = harness.syncState()
            assertTrue(state.firstSyncDone)
            assertEquals(1, state.generation, "the walk continued and was never told it expired")
        }

    private suspend fun Harness.serveBadCursor(cursor: String) {
        (1L..600L).forEach { backend.serverSetStatus(it, "playing") }
        backend.script =
            { route, index -> if (route == "GET changes" && index >= 2) Scripted.WithCursor(cursor) else null }
        signIn()
        pass(3.seconds)
    }

    private fun badCursorTest(cursor: String) =
        harnessTest { harness ->
            harness.serveBadCursor(cursor)

            val state = harness.syncState()
            assertEquals(500L, harness.backend.positionOf(state.cursor), "the stored cursor is the page before's")
            assertEquals(500, harness.inspect { db, _, _ -> db.entries().countOnShelves() }, "nothing of the page")
            assertEquals(false, state.firstSyncDone)
            assertEquals(
                SyncStatus.Failed(LibraryFailure.Other, 0),
                harness.repository.status.value,
            )
            assertEquals(LibraryRead.Failed(LibraryReadFailure.Unreadable), harness.repository.page())

            harness.backend.script = { _, _ -> null }
            harness.pass(LONG_WAIT / 4)
            assertTrue(harness.syncState().firstSyncDone, "the next good page was applied")
            assertEquals(600, harness.inspect { db, _, _ -> db.entries().countOnShelves() })
            assertNotNull(harness.syncState().cursor)
        }

    @Test
    fun aPageCursorWithASpaceIsRefused() = badCursorTest("a b")

    @Test
    fun anEmptyPageCursorIsRefused() = badCursorTest("")

    @Test
    fun aPageCursorOf73CharactersIsRefused() = badCursorTest("a".repeat(73))

    @Test
    fun aPageCursorWithPlusAndSlashIsRefused() = badCursorTest("ab+/")
}
