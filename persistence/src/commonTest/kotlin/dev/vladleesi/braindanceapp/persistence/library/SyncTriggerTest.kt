// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SyncTriggerTest {
    @Test
    fun adoptingAnAccountStartsARunAtOnce() =
        harnessTest { harness ->
            harness.signIn()
            harness.settle()

            assertEquals(1, harness.backend.count("GET changes"))
            assertEquals(
                1,
                harness.backend.requestTimes
                    .distinct()
                    .size,
                "all at the same moment",
            )
        }

    @Test
    fun comingToTheForegroundRunsAtMostOncePerMinute() =
        harnessTest { harness ->
            harness.signInAndSync()
            val base = harness.backend.count("GET changes")

            harness.pass(10.seconds)
            harness.repository.foreground()
            harness.pass(1.seconds)
            assertEquals(base + 1, harness.backend.count("GET changes"))
            harness.pass(30.seconds)
            harness.repository.foreground()
            harness.pass(5.seconds)
            assertEquals(base + 1, harness.backend.count("GET changes"), "inside the minute")
            harness.pass(30.seconds)
            harness.repository.foreground()
            harness.pass(5.seconds)

            assertEquals(base + 2, harness.backend.count("GET changes"))
        }

    @Test
    fun aLocalChangeIsPushedTwoSecondsLaterAndWritesMergeIntoOneRun() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.readGame(6)
            harness.pass(10.seconds)

            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(1_900.milliseconds)
            assertEquals(0, harness.backend.count("POST sync"), "debounced")
            harness.repository.setStatus(6, LibraryStatus.Playing)
            harness.pass(1_900.milliseconds)
            assertEquals(0, harness.backend.count("POST sync"), "the second write moved the push back")
            harness.pass(300.milliseconds)

            assertEquals(1, harness.backend.count("POST sync"))
            assertEquals(setOf(5L, 6L), harness.backend.liveEntries().keys)
        }

    @Test
    fun automaticRunsAreAtLeastSixSecondsApart() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.readGame(6)
            harness.pass(10.seconds)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(3.seconds)
            val first = harness.backend.requestTimes.last()
            harness.repository.setStatus(6, LibraryStatus.Playing)
            harness.pass(30.seconds)

            val syncs =
                harness.backend.requests.indices
                    .filter {
                        harness.backend.requests[it] == "POST sync"
                    }.map { harness.backend.requestTimes[it] }
            assertEquals(2, syncs.size)
            assertTrue(syncs[1] - syncs[0] >= 6_000, "gap ${syncs[1] - syncs[0]} after $first")
        }

    @Test
    fun triggersDuringARunMergeIntoOneFollowUp() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.readGame(6)
            harness.pass(10.seconds)
            val held = CompletableDeferred<Unit>()
            harness.backend.gate = { route, index -> if (route == "POST sync" && index == 1) held.await() }
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(3.seconds)
            val syncs = harness.backend.count("POST sync")
            val pulls = harness.backend.count("GET changes")

            harness.repository.setStatus(6, LibraryStatus.Playing)
            harness.repository.foreground()
            harness.repository.setStatus(6, LibraryStatus.Completed)
            // The client gives a request five seconds, so the run is held for less than that.
            harness.pass(3.seconds)
            assertEquals(syncs, harness.backend.count("POST sync"), "nothing starts while a run is in flight")
            held.complete(Unit)
            harness.pass(30.seconds)

            assertEquals(
                pulls + 2,
                harness.backend.count("GET changes"),
                "the first run's pull and exactly one follow-up",
            )
            assertEquals(syncs + 1, harness.backend.count("POST sync"))
        }

    @Test
    fun aPullToRefreshWaitsForItsRun() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.backend.serverSetStatus(8, "playing")

            val result = harness.repository.refreshNow()

            assertEquals(SyncResult.Synced, result)
            assertEquals(1, harness.entry(8)?.shelf)
        }
}
