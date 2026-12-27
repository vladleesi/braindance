// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * How the repository uses the platform's signal (C5-24, C5-31): never before the app comes to the front, collected
 * while it is there, cancelled when it leaves and when the repository closes, collected again with the current state
 * on every return, and never able to break sync, whatever it does.
 */
class NetworkSignalWiringTest {
    @Test
    fun theSignalIsNotCollectedUntilTheAppComesToTheFront() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.pass(10.seconds)

            assertEquals(0, harness.network.collections, "sync runs, and nobody has asked for the network")

            harness.repository.foreground()
            harness.settle()

            assertEquals(1, harness.network.collections)
            assertEquals(1, harness.network.active)
        }

    @Test
    fun theSignalIsCancelledInTheBackgroundAndCollectedAgainOnEachReturn() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.foreground()
            harness.settle()
            harness.repository.background()
            harness.settle()
            assertEquals(0, harness.network.active, "the platform's monitor is stopped")

            harness.repository.foreground()
            harness.settle()
            harness.repository.background()
            harness.settle()
            harness.repository.foreground()
            harness.settle()

            assertEquals(1, harness.network.active)
            assertEquals(3, harness.network.collections, "each return collected again and so delivered the state again")
        }

    @Test
    fun closingTheRepositoryCancelsTheSignal() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.foreground()
            harness.settle()
            assertEquals(1, harness.network.active)

            harness.stop()
            harness.settle()

            assertEquals(0, harness.network.active)
        }

    @Test
    fun aNetworkThatComesBackAfterTheServerCouldNotBeReachedBringsARunInAFewSeconds() =
        harnessTest { harness ->
            harness.network.comeUp()
            harness.goOffline()
            harness.signIn()
            harness.repository.foreground()
            harness.pass(60.seconds)
            val failedRuns = harness.reports.size
            assertTrue(failedRuns >= 3, "$failedRuns runs failed")
            harness.network.goDown()
            harness.settle()
            harness.goOnline()
            val before = harness.backend.count("GET changes")
            val backAt = harness.clock.now().toEpochMilliseconds()
            harness.network.comeUp()
            harness.pass(4.seconds)

            assertTrue(harness.backend.count("GET changes") > before, "the retry reached the server")
            val first = harness.backend.requestTimes.first { it >= backAt }
            assertTrue(first - backAt in 1_000..3_300, "the request came ${first - backAt} ms after the network")
            assertEquals(true, harness.repository.status.value is SyncStatus.Idle)
        }

    @Test
    fun aFailureWhileTheAppWasAwayIsRetriedWhenItComesBackEvenInsideTheForegroundThrottle() =
        harnessTest { harness ->
            harness.goOffline()
            harness.signIn()
            harness.repository.foreground()
            harness.pass(30.seconds)
            harness.repository.background()
            harness.settle()
            harness.goOnline()
            val before = harness.backend.count("GET changes")

            // Back within the minute that the foreground trigger itself keeps apart: only the signal can help.
            harness.pass(10.seconds)
            harness.repository.foreground()
            harness.pass(4.seconds)

            assertTrue(harness.backend.count("GET changes") > before, "the return delivered the network's state")
        }

    @Test
    fun aSignalThatThrowsAtCollectionIsCaughtAndASignalThatWorksLaterStillCounts() =
        harnessTest { harness ->
            harness.network.failure = IllegalStateException("The connectivity service is gone")
            harness.goOffline()
            harness.signIn()
            harness.repository.foreground()
            harness.pass(60.seconds)

            assertEquals(false, harness.repository.closed, "the repository goes on")
            assertTrue(harness.reports.size >= 3, "sync follows the backoff as if there were no signal")
            assertEquals(1, harness.network.collections)

            harness.network.failure = null
            harness.repository.background()
            harness.settle()
            harness.repository.foreground()
            harness.settle()
            harness.network.goDown()
            harness.goOnline()
            val before = harness.backend.count("GET changes")
            harness.network.comeUp()
            harness.pass(4.seconds)

            assertEquals(2, harness.network.collections, "the next return collected again")
            assertTrue(harness.backend.count("GET changes") > before, "and the signal works as usual")
        }
}
