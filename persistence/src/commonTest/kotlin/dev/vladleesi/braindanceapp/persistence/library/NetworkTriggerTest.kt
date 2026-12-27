// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * What the platform's word on the network does to sync timing (C5-24 to C5-31). The controller is driven alone, with
 * runs that end as a test says, so that every row of the decision table has its own case: a network that comes back
 * after a failure to reach the server cuts the wait to a retry in one to three seconds, once per failure, and never
 * more often than the spacing allows, never before a wait the server asked for, and never after a failure that was the
 * server's own. The repository's use of the signal has its own cases at the end.
 */
class NetworkTriggerTest {
    /** A controller whose runs take no time and end with whatever [next] says. */
    private class Rig(
        tests: TestScope,
        seed: Int = 1,
    ) {
        val clock = TestClock(tests.testScheduler)
        val starts = mutableListOf<Long>()
        var next: () -> RunOutcome = { RunOutcome.Failed(LibraryFailure.Network, null) }

        /** While set, a run waits for it before it ends. */
        var hold: CompletableDeferred<Unit>? = null
        val controller =
            SyncController(
                scope = tests.backgroundScope,
                clock = clock,
                random = Random(seed),
                execute = {
                    starts += seconds()
                    hold?.await()
                    RunReport(
                        epoch = 0,
                        outcome = next(),
                        rejection = null,
                        serverChanged = false,
                        touchedGames = emptySet(),
                        listGone = false,
                        moreWork = false,
                        nextAttemptAt = null,
                        requests = 1,
                    )
                },
                onReport = { _, _ -> },
                pendingCount = { 1 },
            ).also { it.start() }

        /** Virtual time since the clock began, in milliseconds. */
        fun seconds(): Long = clock.now().toEpochMilliseconds() - TestClock.START
    }

    private fun TestScope.pass(duration: Duration) {
        advanceTimeBy(duration)
        runCurrent()
    }

    private fun rigTest(
        seed: Int = 1,
        body: suspend TestScope.(Rig) -> Unit,
    ) = runTest { body(Rig(this, seed)) }

    private val down = NetworkState(usable = false)
    private val wifi = NetworkState(usable = true, identity = "wifi")
    private val cellular = NetworkState(usable = true, identity = "cellular")

    /** Three runs that fail to reach the server, after which the next one waits about a minute. */
    private fun TestScope.threeFailures(rig: Rig) {
        rig.controller.networkChanged(wifi)
        rig.controller.adopted(null)
        pass(30.seconds)
        assertEquals(3, rig.starts.size, "runs at ${rig.starts}")
    }

    // N1, N3, N7, N11

    @Test
    fun aNetworkThatComesBackAfterAFailureToReachTheServerRetriesInOneToThreeSeconds() =
        rigTest { rig ->
            threeFailures(rig)
            rig.controller.networkChanged(down)
            pass(5.seconds)
            val backAt = rig.seconds()
            rig.controller.networkChanged(wifi)
            pass(3.seconds + 200.milliseconds)

            assertEquals(4, rig.starts.size, "the fourth run came at ${rig.starts}")
            val wait = rig.starts.last() - backAt
            assertTrue(wait in 1_000..3_000, "the run came $wait ms after the network came back")
        }

    @Test
    fun theRetryKeepsCountingFailuresSoAFailingRetryWaitsLonger() =
        rigTest { rig ->
            threeFailures(rig)
            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            pass(4.seconds)
            assertEquals(4, rig.starts.size)

            assertEquals(4, rig.controller.failureCount(), "the failures were not reset by the early retry")
            val failedAt = rig.seconds()
            pass(10.seconds)
            assertEquals(4, rig.starts.size, "the next wait is the grown backoff, not another early retry")
            assertTrue(rig.controller.backoffActive(), "after $failedAt ms")
        }

    @Test
    fun theNetworkTriggersOnlyOneRetryForOneFailure() =
        rigTest { rig ->
            threeFailures(rig)
            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            rig.next = { RunOutcome.Finished }
            pass(4.seconds)
            assertEquals(4, rig.starts.size)
            // Further word from the platform after the run, while nothing failed.
            rig.controller.networkChanged(cellular)
            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            pass(30.seconds)

            assertEquals(4, rig.starts.size, "a network event alone never starts a run: ${rig.starts}")
        }

    @Test
    fun aNetworkThatIsDownNeverStopsTheRunsThatTheBackoffSchedules() =
        rigTest { rig ->
            rig.controller.networkChanged(down)
            rig.controller.adopted(null)
            pass(30.seconds)

            assertEquals(3, rig.starts.size, "no gating on the signal: ${rig.starts}")
        }

    @Test
    fun theSameWordTwiceStartsOneRetryAndNotTwo() =
        rigTest { rig ->
            threeFailures(rig)
            rig.controller.networkChanged(down)
            val before = rig.starts.size
            rig.controller.networkChanged(wifi)
            rig.controller.networkChanged(wifi)
            rig.controller.networkChanged(cellular)
            pass(3.seconds + 500.milliseconds)

            assertEquals(before + 1, rig.starts.size, "one early retry for one failure: ${rig.starts}")
        }

    // N4, N5

    @Test
    fun aFailureOfTheServerKeepsItsBackoffWhateverTheNetworkSays() =
        rigTest { rig ->
            rig.next = { RunOutcome.Failed(LibraryFailure.Unavailable, null) }
            rig.controller.networkChanged(wifi)
            rig.controller.adopted(null)
            pass(30.seconds)
            val before = rig.starts.size

            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            pass(10.seconds)

            assertEquals(before, rig.starts.size, "the server is up and failing: ${rig.starts}")
        }

    @Test
    fun aServerFailureAfterAFailureToReachItIsNotRetriedEarly() =
        rigTest { rig ->
            rig.controller.networkChanged(wifi)
            rig.controller.adopted(null)
            pass(1.seconds)
            // The second run reached the server and was refused as busy.
            rig.next = { RunOutcome.Failed(LibraryFailure.TooManyRequests, null) }
            pass(30.seconds)
            val before = rig.starts.size

            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            pass(5.seconds)

            assertEquals(before, rig.starts.size, "the last failure was the server's: ${rig.starts}")
        }

    @Test
    fun aNetworkThatComesBackWhenNothingFailedStartsNothing() =
        rigTest { rig ->
            rig.next = { RunOutcome.Finished }
            rig.controller.networkChanged(wifi)
            rig.controller.adopted(null)
            pass(10.seconds)
            val before = rig.starts.size

            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            pass(10.seconds)

            assertEquals(before, rig.starts.size)
        }

    // N2, F-C3, F-C4

    @Test
    fun aWaitTheServerAskedForStaysAfterTheNetworkComesBack() =
        rigTest { rig ->
            rig.controller.networkChanged(wifi)
            rig.controller.adopted(null)
            pass(30.seconds)
            // The next failure reached nobody but carries the wait the server asked for earlier.
            rig.next = { RunOutcome.Failed(LibraryFailure.Network, 90.seconds) }
            pass(70.seconds)
            assertEquals(4, rig.starts.size, "the fourth run failed with the server's wait: ${rig.starts}")
            val last = rig.starts.last()
            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            pass(30.seconds)

            assertEquals(last, rig.starts.last(), "nothing runs inside the server's wait: ${rig.starts}")
            pass(120.seconds)
            assertTrue(rig.starts.last() - last >= 90_000, "the run came after the wait: ${rig.starts}")
        }

    @Test
    fun theRetryKeepsSixSecondsFromTheRunThatJustFailed() =
        rigTest { rig ->
            rig.controller.networkChanged(wifi)
            rig.controller.adopted(null)
            pass(100.milliseconds)
            assertEquals(1, rig.starts.size)
            // The network is said to come back half a second after the run failed: one to three seconds is too soon.
            rig.controller.networkChanged(down)
            pass(400.milliseconds)
            rig.controller.networkChanged(wifi)
            pass(10.seconds)

            assertEquals(2, rig.starts.size, "${rig.starts}")
            assertTrue(
                rig.starts[1] - rig.starts[0] >= 6_000,
                "the runs were ${rig.starts[1] - rig.starts[0]} ms apart",
            )
        }

    // N6, N8, N9

    @Test
    fun aNetworkThatReturnedWhileTheRunWasFailingIsActedOnWhenThatFailureIsHandled() =
        rigTest { rig ->
            threeFailures(rig)
            pass(25.seconds)
            val hold = CompletableDeferred<Unit>()
            rig.hold = hold
            // Wait for the fourth run, which is in flight and held.
            pass(60.seconds)
            val before = rig.starts.size
            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            pass(5.seconds)
            assertEquals(before, rig.starts.size, "a run in flight cannot be moved: ${rig.starts}")

            val failedAt = rig.seconds()
            hold.complete(Unit)
            rig.hold = null
            pass(3.seconds + 100.milliseconds)

            assertEquals(before + 1, rig.starts.size, "the failure was retried at once: ${rig.starts}")
            assertTrue(rig.starts.last() - failedAt in 0..3_100, "${rig.starts.last() - failedAt} ms after the failure")
        }

    @Test
    fun aFailureWithTheNetworkUpSinceBeforeTheRunKeepsTheBackoff() =
        rigTest { rig ->
            rig.controller.networkChanged(wifi)
            rig.controller.adopted(null)
            pass(30.seconds)
            val before = rig.starts.size

            // The network has been up all along and the server is still unreachable: waiting is right.
            pass(10.seconds)

            assertEquals(before, rig.starts.size, "no early run for a network that never changed: ${rig.starts}")
        }

    // N12, N13

    @Test
    fun theEndOfASessionDisarmsTheRetryAndKeepsWhatTheNetworkSaid() =
        rigTest { rig ->
            threeFailures(rig)
            rig.controller.reset()
            pass(5.seconds)
            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            pass(10.seconds)

            assertEquals(3, rig.starts.size, "nothing is wanted and nothing is armed: ${rig.starts}")
        }

    @Test
    fun noRunStartsWhileTheAppIsInTheBackgroundAndOneStartsWhenItComesBack() =
        rigTest { rig ->
            threeFailures(rig)
            rig.controller.backgrounded()
            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            pass(10.seconds)
            assertEquals(3, rig.starts.size, "timers run only in the foreground: ${rig.starts}")

            rig.controller.foregrounded()
            pass(5.seconds)

            assertEquals(4, rig.starts.size, "${rig.starts}")
        }

    @Test
    fun aFailingFlushArmsTheRetryToo() =
        rigTest { rig ->
            rig.controller.networkChanged(wifi)
            val flush = async { rig.controller.request(RunKind.Flush) }
            pass(100.milliseconds)
            assertEquals(1, rig.starts.size)
            assertTrue(flush.isCompleted)
            // A flush leaves no retry of its own, so only the network brings one.
            rig.controller.networkChanged(down)
            pass(10.seconds)
            assertEquals(1, rig.starts.size, "no retry without the network: ${rig.starts}")
            rig.controller.networkChanged(wifi)
            pass(4.seconds)

            assertEquals(2, rig.starts.size, "${rig.starts}")
        }

    /**
     * The loop looks at its wait again only when the plan changes. A foreground after failed flushes puts the time of
     * the next run at now while the backoff still holds it for a minute, so the network's return must wake the loop
     * even though that time does not move (fault F-C12b).
     */
    @Test
    fun theNetworkWakesALoopWhoseNextRunTimeDidNotMove() =
        rigTest { rig ->
            rig.controller.networkChanged(wifi)
            repeat(3) {
                val flush = async { rig.controller.request(RunKind.Flush) }
                pass(100.milliseconds)
                assertTrue(flush.isCompleted)
            }
            assertEquals(3, rig.starts.size)
            rig.controller.foregrounded()
            pass(10.seconds)
            assertEquals(3, rig.starts.size, "the backoff of a minute holds the run: ${rig.starts}")
            rig.controller.networkChanged(down)
            rig.controller.networkChanged(wifi)
            pass(4.seconds)

            assertEquals(4, rig.starts.size, "the return of the network brought the run: ${rig.starts}")
        }

    // N16, C5-28

    @Test
    fun aNetworkThatFlapsEverySecondStartsAtMostTenRunsASixtySecondsApartBySixSeconds() =
        rigTest { rig ->
            rig.controller.networkChanged(wifi)
            rig.controller.adopted(null)
            repeat(60) {
                rig.controller.networkChanged(down)
                pass(500.milliseconds)
                rig.controller.networkChanged(wifi)
                pass(500.milliseconds)
            }

            val inWindow = rig.starts.filter { it in 0 until 60_000 }
            assertTrue(inWindow.size <= 10, "${inWindow.size} runs in the first minute: $inWindow")
            assertTrue(inWindow.zipWithNext().all { (a, b) -> b - a >= 6_000 }, "gaps: $inWindow")
            assertTrue(inWindow.size >= 5, "the network did bring retries: $inWindow")
        }

    // F-C8: the delay is jittered from the injected random

    @Test
    fun theRetryDelayIsUniformBetweenOneAndThreeSecondsFromTheInjectedRandom() {
        val delays =
            (1..30).map { seed ->
                var delay = 0L
                runTest {
                    val rig = Rig(this, seed)
                    threeFailures(rig)
                    rig.controller.networkChanged(down)
                    pass(1.seconds)
                    val backAt = rig.seconds()
                    rig.controller.networkChanged(wifi)
                    pass(4.seconds)
                    delay = rig.starts.last() - backAt
                }
                delay
            }

        assertTrue(delays.all { it in 1_000..3_000 }, "delays: $delays")
        assertTrue(delays.toSet().size > 10, "a fixed delay is not jitter: ${delays.toSet()}")
        assertTrue(delays.any { it < 1_700 } && delays.any { it > 2_300 }, "the range is used: $delays")
        assertFalse(delays.isEmpty())
    }

    @Test
    fun aSecondEventAfterTheRetryWasSetDoesNotMoveIt() {
        val moved =
            (1..30).mapNotNull { seed ->
                var plain = 0L
                var flapped = 0L
                runTest {
                    val rig = Rig(this, seed)
                    threeFailures(rig)
                    rig.controller.networkChanged(down)
                    pass(1.seconds)
                    val backAt = rig.seconds()
                    rig.controller.networkChanged(wifi)
                    pass(4.seconds)
                    plain = rig.starts.last() - backAt
                }
                runTest {
                    val rig = Rig(this, seed)
                    threeFailures(rig)
                    rig.controller.networkChanged(down)
                    pass(1.seconds)
                    val backAt = rig.seconds()
                    rig.controller.networkChanged(wifi)
                    pass(200.milliseconds)
                    rig.controller.networkChanged(cellular)
                    pass(4.seconds)
                    flapped = rig.starts.last() - backAt
                }
                (seed to (plain to flapped)).takeIf { plain != flapped }
            }

        assertTrue(moved.isEmpty(), "a second event moved the retry: $moved")
    }
}
