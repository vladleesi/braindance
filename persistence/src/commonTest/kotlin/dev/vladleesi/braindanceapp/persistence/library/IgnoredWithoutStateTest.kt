// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * What the real server's `ignored` answers without state mean for the three kinds of change, reached through real
 * pruned tombstones and real times (decision S4): a removal of a game the server has no row for ends with the game
 * absent on both sides, an add that a removal at or after it beats ends with the game off the list, and a removal
 * that a newer add beats puts the game back as the server holds it.
 */
class IgnoredWithoutStateTest {
    @Test
    fun aRemovalForAGameTheServerNoLongerHasLeavesNoStaleShadowBehind() =
        harnessTest { harness ->
            harness.backend.tombstoneCap = 2
            listOf(10L, 11L, 12L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.removeFromCollection(10)
            harness.pass(3.seconds)
            // Another device removes all three. The first tombstone is pruned, so the server has no row for game 10.
            listOf(10L, 11L, 12L).forEach { harness.backend.serverRemove(it) }
            harness.backend.script = { route, _ -> if (route == "GET changes") Scripted.Unreachable else null }
            harness.pass(LONG_WAIT / 20)

            assertNull(harness.entry(10), "the removal was answered ignored without an entry")
            assertEquals(0, harness.pendingRows().size)

            // Adding the game again with the status the stale shadow held must not be dropped as a no-op.
            harness.repository.setStatus(10, LibraryStatus.Playing)
            harness.goOnline()
            harness.pass(LONG_WAIT)
            assertTrue(10L in harness.backend.liveEntries(), "the new add reached the server")
            assertEquals("playing", harness.entry(10)?.status)
        }

    @Test
    fun aSetTheServerIgnoresAgainstAPrunedDeletionEndsAtOnceWithTheGameAbsent() =
        harnessTest { harness ->
            harness.backend.tombstoneCap = 2
            listOf(10L, 11L, 12L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.setStatus(10, LibraryStatus.Completed)
            harness.pass(3.seconds)
            listOf(10L, 11L, 12L).forEach { harness.backend.serverRemove(it) }
            harness.backend.script = { route, _ -> if (route == "GET changes") Scripted.Unreachable else null }
            harness.pass(LONG_WAIT / 20)

            assertNull(harness.entry(10), "the set was answered ignored without an entry, and the game is gone")
            assertEquals(0, harness.pendingRows().size, "it does not retry")
            assertNull(harness.failure())
        }

    @Test
    fun aNewerChangeMadeWhileTheIgnoredSetWasInFlightIsKeptWithoutTheOldShadowAndThenEnds() =
        harnessTest { harness ->
            harness.backend.tombstoneCap = 2
            listOf(10L, 11L, 12L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.signInAndSync()
            harness.repository.readGame(10)
            harness.pass(1.seconds)
            // The pull stays out of reach, so only the answers to the sends change what the device holds.
            harness.backend.script = { route, _ -> if (route == "GET changes") Scripted.Unreachable else null }
            val first = harness.hold("POST sync", 1)
            val second = harness.hold("POST sync", 2)
            harness.repository.setStatus(10, LibraryStatus.Completed)
            harness.settle()
            harness.passUntilPosts(1)
            // While the first send waits, another device deletes the game and the server prunes it.
            listOf(10L, 11L, 12L).forEach { harness.backend.serverRemove(it) }
            harness.repository.setStatus(10, LibraryStatus.Dropped)
            harness.settle()
            first.complete(Unit)
            harness.pass(4.seconds)

            val kept = harness.entry(10)
            assertEquals("dropped", kept?.status, "the newer intent stays on show")
            assertNull(kept?.serverStatus, "but the shadow of the server's old state is cleared")
            assertEquals(2, harness.pendingEntry(10)?.revision)

            second.complete(Unit)
            harness.pass(LONG_WAIT / 20)
            assertNull(harness.entry(10), "the newer change is judged against the deletion as well")
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.failure())
        }

    @Test
    fun anAddThatARemovalBeatsLeavesTheGameOffTheList() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "L")
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.pass(1.seconds)
            harness.goOffline()
            harness.pass(4.seconds)
            // Another device puts the game on the list and then takes it off, both before this device's add.
            harness.backend.serverAddToList(LIST_A, 5)
            harness.pass(15.seconds)
            harness.repository.setOnList(LIST_A, 5, true)
            harness.pass(10.seconds)
            harness.backend.serverRemoveFromList(LIST_A, 5)
            harness.backend.unavailableGames += 5
            harness.goOnline()
            harness.pass(10.seconds)
            // IGDB cannot judge the game, so the add waits, and the same run's pull learns of the removal.
            assertTrue(harness.pendingFor(KIND_LIST_ITEM, "$LIST_A/5") != null, "the add was deferred")

            harness.backend.unavailableGames.clear()
            harness.pass(LONG_WAIT / 10)

            assertNull(harness.item(LIST_A, 5), "the add was answered ignored without an item")
            assertEquals(0, harness.pendingRows().size)
            assertEquals(emptyList(), harness.listGameIds(LIST_A))
            assertNull(harness.failure())
        }

    @Test
    fun aRemovalThatANewerAddBeatsPutsTheGameBackOnTheList() =
        harnessTest(limits = RunLimits(maxPushes = 1, maxChanges = 1)) { harness ->
            harness.backend.serverCreateList(LIST_A, "L")
            harness.backend.serverAddToList(LIST_A, 5)
            harness.signInAndSync()
            harness.repository.readGame(9)
            harness.pass(1.seconds)
            harness.goOffline()
            harness.repository.setStatus(9, LibraryStatus.Playing)
            harness.pass(8.seconds)
            harness.repository.setOnList(LIST_A, 5, false)
            harness.pass(2.seconds)
            // Another device takes the game off and puts it back, after this device's removal.
            harness.pass(2.seconds)
            harness.backend.serverRemoveFromList(LIST_A, 5)
            harness.pass(3.seconds)
            harness.backend.serverAddToList(LIST_A, 5)
            harness.goOnline()
            harness.pass(LONG_WAIT / 10)

            val row = harness.item(LIST_A, 5)
            assertTrue(row?.present == true, "the game is on the list as the server holds it")
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.failure())
            assertEquals(listOf(5L), harness.listGameIds(LIST_A))
        }
}
