// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

/** An [Analytics] that keeps what it was given, each event as its name and parameters. */
class RecordingAnalytics : Analytics {
    private val events = mutableListOf<Pair<String, Map<String, String>>>()

    /** The events reported so far, in order. */
    val reported: List<Pair<String, Map<String, String>>> get() = events.toList()

    override fun track(event: AnalyticsEvent) {
        events += event.name to event.parameters
    }

    /** Forgets what was reported. */
    fun clear() = events.clear()
}
