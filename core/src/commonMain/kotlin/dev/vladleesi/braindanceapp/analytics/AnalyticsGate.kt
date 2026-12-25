// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

/**
 * What stands between the shared code and a counting service. It starts closed and drops every event. While [open], it
 * hands each event to the sink it was opened with, and after [close] it drops them again. It keeps nothing: an event
 * that happens while it is closed is never sent later. It lives in one thread, like the browser it serves.
 */
class AnalyticsGate : Analytics {
    private var sink: Analytics? = null

    /** Whether events pass now. */
    val isOpen: Boolean get() = sink != null

    /** Passes every event from now on to [sink], until [close]. Opening again replaces the sink. */
    fun open(sink: Analytics) {
        this.sink = sink
    }

    /** Drops every event from now on. */
    fun close() {
        sink = null
    }

    override fun track(event: AnalyticsEvent) {
        sink?.track(event)
    }
}
