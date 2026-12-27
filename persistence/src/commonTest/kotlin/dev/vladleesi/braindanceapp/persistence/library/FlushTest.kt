// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.sqlite.SQLiteException
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class FlushTest {
    private suspend fun Harness.withPending(count: Int = 1) {
        signInAndSync()
        goOffline()
        (1L..count).forEach { repository.readGame(it) }
        (1L..count).forEach { repository.setStatus(it, LibraryStatus.Playing) }
        pass(3.seconds)
        backend.requests.clear()
        backend.requestTimes.clear()
    }

    @Test
    fun withNothingPendingItAnswersSavedAtOnce() =
        harnessTest { harness ->
            harness.signInAndSync()

            assertEquals(FlushResult.Saved, harness.repository.flush(10.seconds))
            assertEquals(0, harness.backend.count("POST sync"))
        }

    @Test
    fun itSendsWhatIsPendingAndSendsOnlyThat() =
        harnessTest { harness ->
            harness.withPending(3)
            harness.goOnline()

            assertEquals(FlushResult.Saved, harness.repository.flush(10.seconds))

            assertEquals(3, harness.backend.liveEntries().size)
            assertEquals(0, harness.backend.count("GET changes"), "the copy is deleted next, so nothing is pulled")
            assertEquals(0, harness.repository.pending.value)
        }

    @Test
    fun aServerThatNeverAnswersEndsTheWaitAtTheTimeout() =
        harnessTest { harness ->
            harness.withPending()
            harness.goOnline()
            val never = CompletableDeferred<Unit>()
            harness.backend.gate = { route, _ -> if (route == "POST sync") never.await() }
            val started = harness.clock.now()

            val result = harness.repository.flush(10.seconds)

            assertEquals(FlushResult.NotSaved(1, LibraryFailure.Network), result)
            assertEquals(10.seconds, harness.clock.now() - started, "it waited exactly the time it was given")
        }

    @Test
    fun aFailedRunSaysWhy() =
        harnessTest { harness ->
            harness.withPending()
            harness.backend.script =
                { route, _ -> if (route == "POST sync") Scripted.Status(503, "library_busy") else null }

            val result = harness.repository.flush(10.seconds)

            assertEquals(FlushResult.NotSaved(1, LibraryFailure.Unavailable), result)
        }

    @Test
    fun aWaitThatDoesNotFitInTheTimeLeftAnswersTooManyRequestsAtOnce() =
        harnessTest { harness ->
            harness.withPending()
            harness.backend.script =
                { route, _ ->
                    if (route ==
                        "POST sync"
                    ) {
                        Scripted.Status(429, "rate_limited", retryAfter = 60)
                    } else {
                        null
                    }
                }
            assertEquals(FlushResult.NotSaved(1, LibraryFailure.TooManyRequests), harness.repository.flush(10.seconds))
            harness.backend.requests.clear()
            val started = harness.clock.now()

            val result = harness.repository.flush(10.seconds)

            assertEquals(FlushResult.NotSaved(1, LibraryFailure.TooManyRequests), result)
            assertEquals(0, harness.backend.requests.size, "no request while the server's wait runs")
            assertTrue(harness.clock.now() - started < 1.seconds)
        }

    @Test
    fun aRefusedSessionEndsTheFlush() =
        harnessTest { harness ->
            harness.withPending()
            harness.backend.script = { route, _ -> if (route == "POST sync") Scripted.Status(401) else null }

            assertEquals(FlushResult.SessionEnded, harness.repository.flush(10.seconds))
        }
    // The settle: what a flush answers while the copy on the device is not ready yet (C2-3, C2-4, C2-14)

    private suspend fun Harness.storeTwoChangesAndRestart() {
        withPending(2)
        stop()
        goOnline()
        start()
    }

    @Test
    fun aFlushBeforeTheStoreOpensCountsItsChanges() =
        harnessTest { harness ->
            harness.storeTwoChangesAndRestart()

            val result = harness.repository.flush(10.seconds)

            assertEquals(FlushResult.Saved, result)
            assertEquals(2, harness.backend.liveEntries().size, "the stored changes were sent, not skipped")
            assertEquals(0, harness.repository.pending.value)
        }

    @Test
    fun theBoundIncludesTheSettle() =
        runTest {
            val files = FlakyDatabaseFiles()
            val harness = Harness(this, files = files)
            try {
                harness.withPending(2)
                harness.stop()
                harness.goOnline()
                files.hold = CompletableDeferred()
                harness.start()
                val started = harness.clock.now()

                val result = harness.repository.flush(10.seconds)

                assertEquals(FlushResult.Unchecked, result, "an adoption that has not ended is not a count of nothing")
                assertEquals(10.seconds, harness.clock.now() - started)
                assertEquals(0, harness.backend.count("POST sync"))
            } finally {
                files.hold?.complete(Unit)
                harness.cleanUp()
            }
        }

    @Test
    fun aSlowStoreAndASilentServerStillAnswerAtTheBound() =
        runTest {
            val files = FlakyDatabaseFiles()
            val harness = Harness(this, files = files)
            try {
                harness.withPending(2)
                harness.stop()
                harness.goOnline()
                val never = CompletableDeferred<Unit>()
                harness.backend.gate = { route, _ -> if (route == "POST sync") never.await() }
                val opening = CompletableDeferred<Unit>()
                files.hold = opening
                harness.start()
                launch {
                    delay(4.seconds)
                    opening.complete(Unit)
                }
                val started = harness.clock.now()

                val result = harness.repository.flush(10.seconds)

                assertEquals(FlushResult.NotSaved(2, LibraryFailure.Network), result)
                assertEquals(10.seconds, harness.clock.now() - started, "10 seconds from the call, not from the open")
            } finally {
                harness.cleanUp()
            }
        }

    @Test
    fun aStoreThatCannotOpenIsNotSaved() =
        runTest {
            val files = FlakyDatabaseFiles()
            val harness = Harness(this, files = files)
            try {
                harness.withPending(1)
                harness.stop()
                harness.goOnline()
                files.failure = SQLiteException("Error code: 13, message: database or disk is full")
                harness.start()
                harness.settle()
                val before = files.opens

                val result = harness.repository.flush(10.seconds)

                assertEquals(FlushResult.Unchecked, result)
                assertEquals(before + 1, files.opens, "it asked the store to open once more")
                assertTrue(files.exists(), "nothing was deleted")
                assertEquals(0, harness.backend.count("POST sync"))

                files.failure = null
                assertEquals(FlushResult.Saved, harness.repository.flush(10.seconds), "a try again opens it and sends")
                assertEquals(1, harness.backend.liveEntries().size)
            } finally {
                harness.cleanUp()
            }
        }

    @Test
    fun aSessionThatStaysUnknownEndsAsUnchecked() =
        harnessTest { harness ->
            harness.withPending(1)
            harness.stop()
            harness.sessions.value = AuthState.Unknown
            harness.restoreFailure = RuntimeException("keystore")
            harness.start()

            val result = harness.repository.flush(10.seconds)

            assertEquals(FlushResult.Unchecked, result, "nobody knows whether anyone is signed in")
            assertEquals(0, harness.backend.count("POST sync"))
        }

    @Test
    fun aSessionThatIsGoneAnswersSessionEndedAtOnceAndSendsNothing() =
        harnessTest { harness ->
            harness.withPending(1)
            harness.sessions.value = AuthState.SignedOut
            val started = harness.clock.now()

            val result = harness.repository.flush(10.seconds)

            assertEquals(FlushResult.SessionEnded, result)
            assertEquals(started, harness.clock.now(), "no waiting")
            assertEquals(0, harness.backend.count("POST sync"))
        }

    @Test
    fun aSessionThatEndsAtTheBoundAnswersSessionEndedWhateverComesFirst() =
        harnessTest { harness ->
            harness.withPending(1)
            harness.goOnline()
            val never = CompletableDeferred<Unit>()
            harness.backend.gate = { route, _ -> if (route == "POST sync") never.await() }
            // Scheduled before the flush's own timer, so it fires first at the same virtual time.
            launch {
                delay(10.seconds)
                harness.signOut()
            }

            assertEquals(FlushResult.SessionEnded, harness.repository.flush(10.seconds))
        }

    @Test
    fun aSessionThatEndsRightAfterTheBoundNeverLeavesANotSavedWithNothingInIt() =
        harnessTest { harness ->
            harness.withPending(1)
            harness.goOnline()
            val never = CompletableDeferred<Unit>()
            harness.backend.gate = { route, _ -> if (route == "POST sync") never.await() }
            val flushed = async { harness.repository.flush(10.seconds) }
            launch {
                delay(10.seconds)
                harness.signOut()
            }

            val result = flushed.await()

            // The bound won, and then the session was already ended when the answer is read, or it was not yet.
            assertTrue(
                result == FlushResult.SessionEnded || result == FlushResult.NotSaved(1, LibraryFailure.Network),
                "$result",
            )
            assertFalse(result is FlushResult.NotSaved && result.pending == 0, "never a not saved with nothing in it")
        }

    @Test
    fun aSessionThatEndsWhileTheFlushWaitsOutAServerWaitAnswersAtOnce() =
        harnessTest { harness ->
            harness.withPending(1)
            harness.backend.script =
                { route, _ -> if (route == "POST sync") Scripted.Status(429, "rate_limited", retryAfter = 5) else null }
            assertEquals(FlushResult.NotSaved(1, LibraryFailure.TooManyRequests), harness.repository.flush(10.seconds))
            val second = async { harness.repository.flush(10.seconds) }
            harness.pass(1.seconds)
            val endedAt = harness.clock.now()

            harness.signOut()
            harness.settle()

            assertEquals(FlushResult.SessionEnded, second.await())
            assertTrue(harness.clock.now() - endedAt < 1.seconds, "it did not wait out the server's 5 seconds")
        }

    @Test
    fun aFlushThatCannotFinishNeverCountsZero() {
        assertEquals(FlushResult.Saved, flushResultFor(0, LibraryFailure.Network), "nothing left is saved")
        assertEquals(FlushResult.NotSaved(2, LibraryFailure.Unavailable), flushResultFor(2, LibraryFailure.Unavailable))
    }

    /**
     * The client gives up on a request after 5 seconds and sends it again, up to twice. The server answers none of the
     * attempts until [Harness.hold] lets it, so one run is in flight for about 15 seconds, and the player taps Try
     * again after the first 10.
     */
    @Test
    fun aSecondFlushJoinsTheRunInFlight() =
        harnessTest { harness ->
            harness.withPending(1)
            harness.goOnline()
            val held = CompletableDeferred<Unit>()
            harness.backend.gate = { route, _ -> if (route == "POST sync") held.await() }

            val first = harness.repository.flush(10.seconds)
            assertEquals(FlushResult.NotSaved(1, LibraryFailure.Network), first)
            val attemptsBefore = harness.backend.count("POST sync")
            val second = async { harness.repository.flush(10.seconds) }
            harness.pass(1.seconds)
            held.complete(Unit)
            harness.pass(1.seconds)

            assertEquals(FlushResult.Saved, second.await())
            assertEquals(
                attemptsBefore,
                harness.backend.count("POST sync"),
                "the second flush sent nothing of its own: the run in flight had it",
            )
            assertEquals(1, harness.backend.liveEntries().size)
        }
}
