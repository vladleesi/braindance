// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.repository.LibraryFailure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration

/**
 * The library changes made on this device that the server has not confirmed yet, which only the Android and iOS apps
 * keep. Sign-out asks it to send them first. The web keeps no such changes, so it uses [None].
 */
interface LibraryOutbox {
    /** How many changes made on this device the server has not confirmed. */
    val pending: StateFlow<Int>

    /** What the session ending dropped before it was sent or could be counted, until [acknowledgeLost]. */
    val lost: StateFlow<LostChanges>

    /**
     * Sends every pending change and returns once none is left, a send fails, or [timeout] passes. It sends only: the
     * device's copy is deleted next. [timeout] counts from the call and includes the wait for the device's copy to be
     * ready, so a copy that never opens answers [FlushResult.Unchecked] and not [FlushResult.NotSaved] with nothing in
     * it.
     */
    suspend fun flush(timeout: Duration): FlushResult

    /** The next session end drops pending changes without counting them as lost. */
    fun forgetPendingOnSessionEnd()

    /** Undoes [forgetPendingOnSessionEnd] when the sign-out it was for did not happen. */
    fun keepCountingPending()

    /** The player has seen how many changes were lost. */
    fun acknowledgeLost()

    /** An outbox with nothing in it, for the web. */
    object None : LibraryOutbox {
        override val pending: StateFlow<Int> = MutableStateFlow(0)
        override val lost: StateFlow<LostChanges> = MutableStateFlow(LostChanges.None)

        override suspend fun flush(timeout: Duration): FlushResult = FlushResult.Saved

        override fun forgetPendingOnSessionEnd() = Unit

        override fun keepCountingPending() = Unit

        override fun acknowledgeLost() = Unit
    }
}

/**
 * What a session end dropped. [count] is how many changes were counted, and [uncounted] says that some could not be
 * counted at all: the device's copy could not be read or opened, so nobody knows how many were pending, or whether any
 * were. A number would then understate the loss, so the player is told without one. [unreadable] says the copy could
 * not be read while the player was still signed in, so what was pending on it was lost without a session end.
 */
data class LostChanges(
    val count: Int = 0,
    val uncounted: Boolean = false,
    val unreadable: Boolean = false,
) {
    /** Whether the player must be told. */
    val any: Boolean get() = count > 0 || uncounted || unreadable

    operator fun plus(other: LostChanges) =
        LostChanges(count + other.count, uncounted || other.uncounted, unreadable || other.unreadable)

    companion object {
        val None = LostChanges()
    }
}

/** How a [LibraryOutbox.flush] ended. */
sealed interface FlushResult {
    /** Nothing is pending any more. */
    data object Saved : FlushResult

    /** [pending] changes are still on this device, and [failure] says why. */
    data class NotSaved(
        val pending: Int,
        val failure: LibraryFailure,
    ) : FlushResult

    /** The session ended while sending, or was already gone when the flush began. */
    data object SessionEnded : FlushResult

    /**
     * The device's copy could not be opened or read in time, so nobody knows whether anything is pending. It is never
     * reported as [Saved]: signing out now could drop changes nobody has counted.
     */
    data object Unchecked : FlushResult
}
