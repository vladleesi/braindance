// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import kotlin.test.Test
import kotlin.test.assertEquals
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
}
