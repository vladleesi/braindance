// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class CoverRetriesTest {
    @Test
    fun aFailedLoadIsAskedAgainAfterGrowingDelaysThenGivesUp() =
        runTest {
            val retries = CoverRetries()

            retries.onError()
            val first = launch(start = CoroutineStart.UNDISPATCHED) { retries.waitAndRetry() }
            advanceTimeBy(999)
            assertEquals(0, retries.attempt, "not before the first delay")
            assertFalse(retries.failed)
            advanceTimeBy(2)
            first.join()
            assertEquals(1, retries.attempt)
            assertFalse(retries.failed, "the placeholder stays while a try is left")

            retries.onError()
            val second = launch(start = CoroutineStart.UNDISPATCHED) { retries.waitAndRetry() }
            advanceTimeBy(2_999)
            assertEquals(1, retries.attempt, "the second wait is longer")
            advanceTimeBy(2)
            second.join()
            assertEquals(2, retries.attempt)
            assertFalse(retries.failed)

            retries.onError()
            retries.waitAndRetry()
            assertEquals(2, retries.attempt, "no third retry")
            assertTrue(retries.failed, "only the last failure shows the title")
        }

    @Test
    fun aLaterAttemptThatSucceedsLeavesTheCardWithItsImage() =
        runTest {
            val retries = CoverRetries()

            retries.onError()
            retries.waitAndRetry()

            assertFalse(retries.failed)
            assertEquals(1, retries.attempt)
        }

    @Test
    fun leavingTheCardCancelsTheWait() =
        runTest {
            val retries = CoverRetries()
            retries.onError()
            val waiting = launch { retries.waitAndRetry() }
            runCurrent()

            waiting.cancel()
            advanceTimeBy(10.seconds.inWholeMilliseconds)

            assertEquals(0, retries.attempt, "a card that left the screen does not ask again")
        }

    @Test
    fun noFailureMeansNoWait() =
        runTest {
            val retries = CoverRetries()

            retries.waitAndRetry()

            assertEquals(0, retries.attempt)
            assertFalse(retries.failed)
        }
}
