// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RunBoundsTest {
    @Test
    fun theBoundsAreFourPushesOneHundredChangesFortyPagesAndOneMinute() {
        val limits = RunLimits()
        assertEquals(4, limits.maxPushes)
        assertEquals(100, limits.maxChanges)
        assertEquals(40, limits.maxPages)
        assertEquals(500, limits.pageSize)
        assertEquals(240 * 1024, limits.maxBodyBytes)
        assertEquals(60.seconds, limits.wallTime)
    }

    @Test
    fun aRunMakesAtMostFourPushesAndALaterRunSendsTheRest() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.inspect { _, store, _ -> (1L..450L).forEach { store.setStatus(it, "playing", null) } }
            harness.goOnline()

            harness.repository.refreshNow()
            assertEquals(4, harness.backend.count("POST sync"), "400 changes in the first run")
            assertEquals(400, harness.backend.liveEntries().size)

            harness.pass(LONG_WAIT / 4)

            assertEquals(5, harness.backend.count("POST sync"))
            assertEquals(450, harness.backend.liveEntries().size)
        }

    @Test
    fun aRunPullsAtMostTheLimitOfPagesAndALaterRunContinues() =
        harnessTest(RunLimits(maxPages = 2)) { harness ->
            (1L..1_600L).forEach { harness.backend.serverSetStatus(it, "playing") }

            harness.signIn()
            harness.settle()
            assertEquals(2, harness.backend.count("GET changes"))
            assertEquals(1_000, harness.inspect { db, _, _ -> db.entries().countOnShelves() })
            assertEquals(false, harness.syncState().firstSyncDone)

            harness.pass(LONG_WAIT / 4)

            assertEquals(4, harness.backend.count("GET changes"))
            assertEquals(1_600, harness.inspect { db, _, _ -> db.entries().countOnShelves() })
            assertEquals(true, harness.syncState().firstSyncDone)
        }

    @Test
    fun aRunThatPassesItsTimeIsStoppedAndLeavesTheDatabaseAsItWas() =
        harnessTest(RunLimits(wallTime = 3.seconds)) { harness ->
            (1L..10L).forEach { harness.backend.serverSetStatus(it, "playing") }
            // The first answer takes four seconds, which the client accepts but the run's own bound does not.
            harness.backend.gate = { route, index -> if (route == "GET changes" && index == 1) delay(4.seconds) }

            harness.signIn()
            harness.pass(3.5.seconds)

            val state = harness.syncState()
            assertEquals(null, state.cursor, "nothing of the page that never arrived was written")
            assertNull(harness.entry(1))
            assertEquals(0, harness.inspect { db, _, _ -> db.entries().countOnShelves() })

            harness.pass(1.minutes)

            assertEquals(
                10,
                harness.inspect { db, _, _ -> db.entries().countOnShelves() },
                "the follow-up run finished the job",
            )
        }

    @Test
    fun aRunThatPassesItsTimeBacksOffLikeAFailureToReachTheServer() =
        harnessTest(RunLimits(wallTime = 3.seconds)) { harness ->
            harness.backend.serverSetStatus(1, "playing")
            // Every answer takes four seconds, so each run ends at its bound.
            harness.backend.gate = { route, _ -> if (route == "GET changes") delay(4.seconds) }

            harness.signIn()
            harness.passUntilRuns(1)
            val started = harness.backend.requestTimes.first()

            assertEquals(
                RunOutcome.TimedOut,
                harness.reports
                    .last()
                    .second.outcome,
            )
            harness.passUntilRuns(2)
            val next = harness.backend.requestTimes.first { it > started + 3_000 }
            // The bound (3 s) and then the first backoff (4 to 6 s), not just the spacing between automatic runs.
            assertTrue(next - started >= 7_000, "the next run waited ${next - started} ms")
        }

    /** A run that hit its bound reaches the player as a failure to reach the server, not as success. */
    @Test
    fun aPullToRefreshThatPassesItsTimeSaysTheServerCouldNotBeReached() =
        harnessTest(RunLimits(wallTime = 3.seconds)) { harness ->
            harness.signInAndSync()
            harness.backend.gate = { route, _ -> if (route == "GET changes") delay(4.seconds) }

            assertEquals(SyncResult.Failed(LibraryFailure.Network), harness.repository.refreshNow())
        }

    @Test
    fun aSummaryRefreshThatPassesItsTimeFailsAsNetwork() =
        harnessTest(RunLimits(wallTime = 3.seconds)) { harness ->
            harness.signInAndSync()
            harness.backend.gate = { route, _ -> if (route == "GET changes") delay(4.seconds) }

            assertEquals(
                LibraryRead.Failed(LibraryReadFailure.Network),
                harness.repository.refreshSummary(Duration.ZERO),
            )
        }

    @Test
    fun aFirstSyncThatPassesItsTimeFailsReadsInsteadOfLeavingThemLoading() =
        harnessTest(RunLimits(wallTime = 3.seconds)) { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.backend.gate = { route, _ -> if (route == "GET changes") delay(4.seconds) }
            harness.signIn()
            harness.passUntilRuns(1)

            val read = withTimeoutOrNull(2.minutes) { harness.repository.page() }

            assertEquals(LibraryRead.Failed(LibraryReadFailure.Network), read)
        }
}
