// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibraryOutbox
import dev.vladleesi.braindanceapp.data.library.LostChanges
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration

/**
 * An outbox the test drives: each flush waits for the answer the test gives it, and every call it gets is written into
 * [calls], in the order of the requests the same list records.
 */
internal class FakeOutbox(
    private val calls: MutableList<String>,
) : LibraryOutbox {
    val pendingCount = MutableStateFlow(0)
    override val pending: StateFlow<Int> = pendingCount
    override val lost: StateFlow<LostChanges> = MutableStateFlow(LostChanges.None)

    /** The answer each flush is waiting for, in the order they were asked, and the bound each was given. */
    val flushes = mutableListOf<CompletableDeferred<FlushResult>>()
    val timeouts = mutableListOf<Duration>()

    override suspend fun flush(timeout: Duration): FlushResult {
        calls += "flush"
        timeouts += timeout
        val answer = CompletableDeferred<FlushResult>()
        flushes += answer
        return answer.await()
    }

    fun answer(
        result: FlushResult,
        flush: Int = flushes.lastIndex,
    ) {
        flushes[flush].complete(result)
    }

    override fun forgetPendingOnSessionEnd() {
        calls += "forget"
    }

    override fun keepCountingPending() {
        calls += "keep"
    }

    override fun acknowledgeLost() = Unit
}
