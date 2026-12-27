// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** One case for each row of the error table: what a failed request leaves, and when the next try may come. */
class SyncErrorTest {
    /** Signs in, syncs, and leaves one change waiting for a push. */
    private suspend fun Harness.withOneChange(gameId: Long = 5) {
        signInAndSync()
        repository.readGame(gameId)
        goOffline()
        repository.setStatus(gameId, LibraryStatus.Playing)
        pass(12.seconds)
        backend.requests.clear()
        backend.requestTimes.clear()
    }

    private fun Harness.syncTimes(): List<Long> =
        backend.requests.indices
            .filter { backend.requests[it] == "POST sync" }
            .map { backend.requestTimes[it] }

    @Test
    fun aRefusedSessionEndsTheSessionOnceAndStopsTheRun() =
        harnessTest { harness ->
            harness.withOneChange()
            harness.backend.script = { route, _ -> if (route == "POST sync") Scripted.Status(401) else null }

            harness.pass(LONG_WAIT / 10)

            assertEquals(1, harness.sessionsEnded)
            assertEquals(0, harness.backend.count("GET changes"), "the run stopped at the push")
        }

    @Test
    fun aRateLimitWaitsForRetryAfter() =
        harnessTest { harness ->
            harness.withOneChange()
            harness.backend.script =
                { route, _ ->
                    if (route ==
                        "POST sync"
                    ) {
                        Scripted.Status(429, "rate_limited", retryAfter = 40)
                    } else {
                        null
                    }
                }
            harness.pass(20.seconds)
            val first = harness.syncTimes().single()
            harness.goOnline()

            harness.pass((first + 39_000 - harness.clock.now().toEpochMilliseconds()).milliseconds)
            assertEquals(1, harness.syncTimes().size, "the server asked for 40 seconds: nothing is sent before then")
            harness.pass(3.seconds)

            assertEquals(2, harness.syncTimes().size)
            assertTrue(harness.syncTimes().last() - first >= 40_000, "waited at least the Retry-After")
            assertNull(harness.pendingEntry(5))
        }

    @Test
    fun aBusyLibraryWaitsForTheLongerOfRetryAfterAndBackoff() =
        harnessTest { harness ->
            harness.withOneChange()
            harness.backend.script =
                { route, _ -> if (route == "POST sync") Scripted.Status(503, "library_busy", retryAfter = 2) else null }
            harness.pass(20.seconds)
            val times = harness.syncTimes()
            harness.goOnline()
            harness.pass(LONG_WAIT / 10)

            assertTrue(times.size >= 3, "the client's own retries came first")
            assertEquals(times.size + 1, harness.syncTimes().size)
            assertNull(harness.pendingEntry(5))
            assertNotNull(harness.entry(5))
        }

    @Test
    fun anInvalidBatchIsBisectedDownToTheSingleBadChange() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.inspect { _, store, _ -> (1L..8L).forEach { store.setStatus(it, "playing", null) } }
            harness.backend.invalid = { it.igdbGameId == 5L }
            harness.goOnline()

            harness.repository.refreshNow()
            harness.pass(LONG_WAIT / 4)

            assertEquals(setOf(1L, 2L, 3L, 4L, 6L, 7L, 8L), harness.backend.liveEntries().keys)
            assertEquals(0, harness.pendingRows().size)
            assertNull(harness.entry(5), "the bad change was reverted")
            assertEquals(
                LibraryNoticeContent.Failed(LibraryFailure.Other),
                harness.repository.notice.value
                    ?.content,
            )
        }

    @Test
    fun aTooLargeBodyHalvesTheBatchUntilItFits() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.inspect { _, store, _ -> (1L..40L).forEach { store.setStatus(it, "playing", null) } }
            harness.backend.maxBody = 1_800
            harness.goOnline()

            harness.repository.refreshNow()
            harness.pass(LONG_WAIT / 4)

            assertEquals(40, harness.backend.liveEntries().size)
            assertTrue(harness.backend.bodySizes.any { it > 1_800 }, "the first, whole batch was refused")
            assertTrue(harness.backend.bodySizes.last() <= 1_800)
        }

    @Test
    fun aLostAnswerIsResentAndTheServerStaysConsistent() =
        harnessTest { harness ->
            harness.withOneChange()
            harness.backend.script = { route, _ -> if (route == "POST sync") Scripted.LostAfterApply else null }
            harness.pass(20.seconds)
            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries(), "the server applied it")
            assertNotNull(harness.pendingEntry(5), "this device does not know that yet")
            harness.goOnline()

            harness.pass(LONG_WAIT / 10)

            assertNull(harness.pendingEntry(5))
            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals("playing", harness.entry(5)?.serverStatus)
        }

    @Test
    fun aServerErrorKeepsEverythingAndBacksOff() =
        harnessTest { harness ->
            harness.withOneChange()
            harness.backend.script =
                { route, _ -> if (route == "POST sync") Scripted.Status(500, "internal") else null }

            harness.pass(30.seconds)

            assertNotNull(harness.pendingEntry(5))
            assertEquals("playing", harness.entry(5)?.status)
            assertEquals(SyncStatus.Failed(LibraryFailure.Unavailable, 1), harness.repository.status.value)
        }

    @Test
    fun aForbiddenAnswerKeepsEverythingToo() =
        harnessTest { harness ->
            harness.withOneChange()
            harness.backend.script =
                { route, _ -> if (route == "POST sync") Scripted.Status(403, "app_check_failed") else null }

            harness.pass(30.seconds)

            assertNotNull(harness.pendingEntry(5))
            assertEquals(SyncStatus.Failed(LibraryFailure.Other, 1), harness.repository.status.value)
        }

    @Test
    fun aLiveListWithoutANameAbortsThePageWithoutMovingTheCursor() =
        harnessTest { harness ->
            harness.signInAndSync()
            val cursor = harness.syncState().cursor
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.backend.serverBreakList(LIST_A)

            harness.repository.refreshNow()
            harness.settle()

            assertEquals(cursor, harness.syncState().cursor)
            assertNull(harness.list(LIST_A))
        }
}
