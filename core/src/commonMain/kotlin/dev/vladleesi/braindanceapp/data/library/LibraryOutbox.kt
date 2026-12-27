// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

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
