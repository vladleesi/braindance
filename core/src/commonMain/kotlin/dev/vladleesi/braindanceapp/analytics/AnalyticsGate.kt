// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.coroutines.CancellationException
import kotlin.concurrent.Volatile

/**
 * What stands between the shared code and a counting service. It starts closed and drops every event. While [open], it
 * hands each event to the sink it was opened with, and after [close] it drops them again. It keeps nothing: an event
 * that happens while it is closed is never sent later.
 *
 * Any thread may call any of its functions: the browser's one thread, a phone's main thread that answers the consent
 * card, and the library's sync, which reports from its own. The one reference is volatile, so a call sees the latest
 * [open] or [close] and hands its event to exactly one sink. An event that began before [close] returned may still
 * reach the sink it was opened with, which must therefore accept calls from any thread.
 *
 * A sink that fails never fails what it counts: the gate logs the class of what was thrown and drops the event, so a
 * sign-in, a search or a save needs no protection of its own. Cancellation passes through.
 */
class AnalyticsGate : Analytics {
    @Volatile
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
        try {
            sink?.track(event)
        } catch (error: CancellationException) {
            throw error
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            // Throwable, not Exception: in the browser a native error of the sink's script is not an Exception.
            // Only the class: a message could carry what the event was made from.
            BLogger.warning(message = "Counting failed: ${error::class.simpleName}")
        }
    }
}
