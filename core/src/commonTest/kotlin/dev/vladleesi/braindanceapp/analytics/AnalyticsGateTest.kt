// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnalyticsGateTest {
    private val login = AnalyticsEvent.Login(LoginMethod.Email)
    private val search = AnalyticsEvent.Search(ResultRange.Some)

    @Test
    fun aNewGateIsClosedAndWhatHappenedBeforeOpeningIsNeverSentLater() {
        val gate = AnalyticsGate()
        val sink = RecordingAnalytics()

        gate.track(login)
        gate.open(sink)

        assertEquals(emptyList(), sink.reported)
    }

    @Test
    fun anOpenGatePassesEveryEventInOrder() {
        val gate = AnalyticsGate()
        val sink = RecordingAnalytics()
        gate.open(sink)

        gate.track(login)
        gate.track(search)

        assertTrue(gate.isOpen)
        assertEquals(listOf("login", "search"), sink.reported.map { it.first })
    }

    @Test
    fun nothingFromAClosedTimeEverArrives() {
        val gate = AnalyticsGate()
        val sink = RecordingAnalytics()
        gate.open(sink)
        gate.track(login)

        gate.close()
        gate.track(search)
        gate.track(search)
        gate.open(sink)
        gate.track(login)

        assertEquals(listOf("login", "login"), sink.reported.map { it.first })
    }

    @Test
    fun closingStopsTheOldSinkEvenAfterAnotherOpened() {
        val gate = AnalyticsGate()
        val first = RecordingAnalytics()
        val second = RecordingAnalytics()
        gate.open(first)
        gate.open(second)

        gate.track(login)
        gate.close()
        assertFalse(gate.isOpen)
        gate.track(login)

        assertEquals(0, first.reported.size)
        assertEquals(1, second.reported.size)
    }

    @Test
    fun aSinkThatFailsNeverReachesTheActionItCountsAndTheNextEventStillArrives() {
        val gate = AnalyticsGate()
        val sink = RecordingAnalytics()
        gate.open { throw IllegalStateException("The service is down") }

        gate.track(login)
        gate.open(sink)
        gate.track(search)

        assertEquals(listOf("search"), sink.reported.map { it.first })
    }

    @Test
    fun cancellationPassesThrough() {
        val gate = AnalyticsGate()
        gate.open { throw CancellationException("Cancelled") }

        assertFailsWith<CancellationException> { gate.track(login) }
    }

    /** A sink that counts, safe to call from any thread, as the gate asks of every sink. */
    private class CountingSink : Analytics {
        val count = MutableStateFlow(0)

        override fun track(event: AnalyticsEvent) = count.update { it + 1 }
    }

    @Test
    fun everyEventFromManyThreadsReachesTheOpenSink() =
        runTest {
            val gate = AnalyticsGate()
            val sink = CountingSink()
            gate.open(sink)

            withContext(Dispatchers.Default) {
                coroutineScope {
                    repeat(WORKERS) { launch { repeat(EVENTS) { gate.track(login) } } }
                }
            }

            assertEquals(WORKERS * EVENTS, sink.count.value)
        }

    @Test
    fun openingAndClosingWhileOtherThreadsReportLosesNoDecisionAndCrashesNothing() =
        runTest {
            val gate = AnalyticsGate()
            val first = CountingSink()
            val second = CountingSink()

            withContext(Dispatchers.Default) {
                coroutineScope {
                    repeat(WORKERS) { launch { repeat(EVENTS) { gate.track(login) } } }
                    launch {
                        repeat(EVENTS) {
                            gate.open(first)
                            gate.open(second)
                            gate.close()
                        }
                    }
                }
            }

            assertFalse(gate.isOpen, "the last call was a close")
            assertTrue(first.count.value + second.count.value <= WORKERS * EVENTS, "no event arrived twice")
            gate.open(first)
            val before = first.count.value
            gate.track(login)
            assertEquals(before + 1, first.count.value, "the gate still works after the storm")
        }

    @Test
    fun theLastOpenFromAnotherThreadIsTheOneEveryLaterEventSees() =
        runTest {
            val gate = AnalyticsGate()
            val sink = CountingSink()

            withContext(Dispatchers.Default) { gate.open(sink) }
            withContext(Dispatchers.Default) { repeat(EVENTS) { gate.track(login) } }

            assertTrue(gate.isOpen)
            assertEquals(EVENTS, sink.count.value)
        }

    private companion object {
        const val WORKERS = 8
        const val EVENTS = 2_000
    }
}
