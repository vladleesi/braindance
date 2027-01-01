// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Signing out sends what is pending within 10 seconds. A run that is already going, for the app or for a pull to
 * refresh, must not make that wait: the flush takes over, and what the cancelled run set out to do is put back for the
 * run after it (decision L2).
 */
class FlushTakeoverTest {
    /**
     * A signed-in account whose next automatic run is a full resync of eleven slow pages: the server's floor has passed
     * the device's cursor, and each answer takes 4 seconds, which is under the client's own limit of 5. The run started
     * by `foreground` is still going when this returns, with more than 30 seconds to go, and the player has a change
     * waiting.
     */
    private suspend fun Harness.duringALongResync() {
        (1L..20L).forEach { backend.serverSetStatus(it, "playing") }
        signInAndSync()
        repository.readGame(99)
        // Pruning passed the cursor this device holds, and another device then added a game, so a walk from the start
        // begins at a number the floor is below.
        backend.floor = backend.head() + 1
        backend.serverSetStatus(30, "playing")
        backend.gate = { route, _ -> if (route == "GET changes") delay(4.seconds) }
        pass(7.seconds)
        repository.foreground()
        pass(9.seconds)
        repository.setStatus(99, LibraryStatus.Playing)
        settle()
    }

    @Test
    fun aFlushTakesOverALongRunAndTheRefreshThatWaitedStillGetsItsRun() =
        harnessTest(limits = RunLimits(pageSize = 2)) { harness ->
            harness.duringALongResync()
            val refresh = async { harness.repository.refreshNow() }
            harness.settle()
            val started = harness.clock.now()

            val flushed = harness.repository.flush(10.seconds)
            val waited = harness.clock.now() - started
            harness.backend.gate = { _, _ -> }
            harness.pass(LONG_WAIT / 20)

            assertEquals(FlushResult.Saved, flushed)
            assertTrue(waited < 10.seconds, "it did not wait out the time it was given ($waited)")
            assertEquals(22, harness.backend.liveEntries().size)
            assertEquals(SyncResult.Synced, refresh.await(), "the refresh that waited gets the run that was put back")
            assertTrue(harness.syncState().firstSyncDone)
        }

    @Test
    fun aFlushDuringAResyncLetsTheWalkResumeAtTheStoredCursorInTheSameGeneration() =
        harnessTest(limits = RunLimits(pageSize = 2)) { harness ->
            harness.duringALongResync()
            val generation = harness.syncState().generation
            assertEquals(2, generation, "the resync began")

            assertEquals(FlushResult.Saved, harness.repository.flush(10.seconds))
            harness.backend.gate = { _, _ -> }
            harness.pass(LONG_WAIT / 20)

            assertEquals(generation, harness.syncState().generation, "no new walk was started")
            assertEquals(false, harness.syncState().resyncing, "and the walk ended")
            // The first sync started a walk and the resync after the 410 started one. A third would be the cancelled
            // walk beginning again from nothing instead of from where it was cut.
            assertEquals(2, harness.backend.cursorsAsked.count { it == null }, "no walk began again from the start")
        }

    @Test
    fun aFlushThenASignOutBeforeTheRequeuedRunStartsLeavesNobodyWaiting() =
        harnessTest(limits = RunLimits(pageSize = 2)) { harness ->
            harness.duringALongResync()
            val refresh = async { harness.repository.refreshNow() }
            harness.settle()
            val flushed = async { harness.repository.flush(10.seconds) }
            harness.settle()

            harness.signOut()
            harness.backend.gate = { _, _ -> }
            harness.settle()
            harness.pass(LONG_WAIT / 20)

            assertTrue(refresh.isCompleted, "the refresh returned")
            assertTrue(flushed.isCompleted, "and so did the flush")
        }

    @Test
    fun aFlushThatTakesOverARequestTheServerAlreadyAppliedAdoptsTheIgnoredAnswer() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            val held = harness.holdAfterApply("POST sync", 1)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.passUntilPosts(1)
            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries(), "the server applied it")

            val flushed = harness.repository.flush(10.seconds)
            held.complete(Unit)
            harness.pass(LONG_WAIT / 20)

            assertEquals(FlushResult.Saved, flushed)
            assertEquals(2, harness.backend.count("POST sync"), "the change was sent again")
            assertEquals(0, harness.pendingRows().size)
            assertEquals("playing", harness.entry(5)?.serverStatus, "the ignored answer's entry was adopted")
            harness.signOut()
            harness.settle()
            assertEquals(0, harness.repository.lost.value.count)
        }

    @Test
    fun aFlushThatCannotBeSentSaysSoWithinItsTime() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.readGame(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(3.seconds)
            val result = harness.repository.flush(10.seconds)
            assertEquals(FlushResult.NotSaved(1, LibraryFailure.Network), result)
            assertNotNull(harness.pendingEntry(5))
            assertNull(harness.failure())
        }

    @Test
    fun aFlushWithAChangeTheServerPutOffSaysItIsUnavailableAtOnce() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.backend.unavailableGames += 5
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(8.seconds)
            val before = harness.backend.count("POST sync")
            val started = harness.clock.now()

            val result = harness.repository.flush(10.seconds)

            assertEquals(FlushResult.NotSaved(1, LibraryFailure.Unavailable), result)
            assertEquals(1, harness.backend.count("POST sync") - before, "one request, not a wait for the time bound")
            assertTrue(harness.clock.now() - started < 10.seconds)
        }

    /**
     * A change the server refused for what is in it is dropped by a run that a flush then takes over. The run's report
     * goes with its cancellation, so what the player must hear of it travels by its own way: the notice, and the game
     * no longer showing as added. This is what a player who then cancels the sign-out sees (C2 Cancel or Not saved).
     */
    @Test
    fun aRejectionCommittedBeforeAFlushTakeoverStillReachesThePlayer() =
        harnessTest { harness ->
            harness.signInAndSync()
            listOf(5L, 6L, 7L).forEach { harness.repository.readGame(it) }
            harness.goOffline()
            listOf(5L, 6L, 7L).forEach { harness.repository.setStatus(it, LibraryStatus.Playing) }
            harness.pass(3.seconds)
            harness.backend.refuseBatch = { batch ->
                if (batch.any { it.igdbGameId == 5L }) Scripted.Status(400, "invalid_status") else null
            }
            val posts = harness.backend.count("POST sync")
            val held = harness.hold("POST sync", posts + 3)
            harness.goOnline()
            harness.passUntilPosts(posts + 3)
            assertNull(harness.entry(5), "the run had already committed the refusal of game 5")
            harness.repository.dismiss(
                harness.repository.notice.value
                    ?.id ?: 0,
            )

            val flushed = harness.repository.flush(10.seconds)
            held.complete(Unit)
            harness.pass(1.minutes)

            // Not Saved: a sign-out would clear the notice, so the flush says that a change was refused.
            assertEquals(FlushResult.Refused, flushed)
            assertEquals(LibraryFailure.ChangeNotSaved, harness.failure(), "the player was told the change was refused")
            assertEquals(
                GameStanding.NotInLibrary,
                harness.repository.memory.value.games[5]
                    ?.standing,
            )
        }
}
