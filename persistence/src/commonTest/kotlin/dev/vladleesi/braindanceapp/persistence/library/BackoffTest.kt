// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class BackoffTest {
    /** When each run started and ended. Requests under 3.2 seconds apart are the client's retries of one run. */
    private fun Harness.runs(): List<Pair<Long, Long>> {
        val runs = ArrayList<Pair<Long, Long>>()
        for (time in backend.requestTimes) {
            val last = runs.lastOrNull()
            if (last != null &&
                time - last.second <= 3_200
            ) {
                runs[runs.lastIndex] = last.first to time
            } else {
                runs += time to time
            }
        }
        return runs
    }

    private fun Harness.runStarts(): List<Long> = runs().map { it.first }

    @Test
    fun retriesFollowTheScheduleWithJitterAndStopGrowingAtFifteenMinutes() =
        harnessTest { harness ->
            harness.goOffline()
            harness.signIn()
            harness.pass(2.hours)

            val gaps = harness.runs().zipWithNext { a, b -> (b.first - a.second) / 1000.0 }
            val bases = listOf(5, 15, 60, 300, 900, 900)
            assertTrue(gaps.size >= bases.size, "gaps: $gaps")
            bases.forEachIndexed { index, base ->
                assertTrue(
                    gaps[index] in base * 0.8..base * 1.2 + 0.5,
                    "gap ${index + 1} was ${gaps[index]} for base $base",
                )
            }
        }

    @Test
    fun aSuccessfulRunResetsTheSchedule() =
        harnessTest { harness ->
            harness.goOffline()
            harness.signIn()
            harness.pass(2.minutes)
            harness.goOnline()
            harness.pass(10.minutes)
            assertEquals(null, (harness.repository.status.value as? SyncStatus.Failed))
            harness.goOffline()
            val before = harness.runStarts().size
            harness.repository.foreground()
            harness.pass(10.seconds)
            harness.pass(1.minutes)

            val starts = harness.runStarts()
            assertTrue(starts.size > before)
            val runs = harness.runs()
            val gap = (runs[before + 1].first - runs[before].second) / 1000.0
            assertTrue(gap < 7, "the first retry after a good run waits about 5 seconds, not the grown wait: $gap")
        }

    @Test
    fun nothingRunsInTheBackgroundUntilTheAppReturns() =
        harnessTest { harness ->
            harness.goOffline()
            harness.signIn()
            harness.pass(20.seconds)
            harness.repository.background()
            val count = harness.backend.requests.size

            harness.pass(30.minutes)
            assertEquals(count, harness.backend.requests.size, "the waiting retry paused")

            harness.goOnline()
            harness.repository.foreground()
            harness.pass(30.seconds)

            assertTrue(harness.backend.requests.size > count)
        }

    @Test
    fun aRunThePlayerAsksForSkipsBackoff() =
        harnessTest { harness ->
            harness.goOffline()
            harness.signIn()
            harness.pass(20.seconds)
            harness.pass(30.seconds)
            harness.goOnline()
            val before = harness.backend.requests.size

            val result = harness.repository.refreshNow()

            assertEquals(SyncResult.Synced, result)
            assertTrue(harness.backend.requests.size > before)
        }

    @Test
    fun aRunThePlayerAsksForStillWaitsOutRetryAfter() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.backend.script =
                { route, _ ->
                    if (route ==
                        "GET changes"
                    ) {
                        Scripted.Status(429, "rate_limited", retryAfter = 600)
                    } else {
                        null
                    }
                }
            harness.repository.refreshNow()
            val before = harness.backend.requests.size
            harness.goOnline()

            val result = harness.repository.refreshNow()

            assertEquals(SyncResult.Failed(LibraryFailure.TooManyRequests), result)
            assertEquals(before, harness.backend.requests.size, "no request while the server's wait runs")
        }
}
