// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibraryOutbox
import kotlin.time.Duration

/** An outbox that writes what is asked of it into [calls], so that a test sees the order against the requests. */
internal class RecordingOutbox(
    private val inner: LibraryOutbox,
    private val calls: MutableList<String>,
) : LibraryOutbox by inner {
    override suspend fun flush(timeout: Duration): FlushResult {
        calls += "flush"
        return inner.flush(timeout)
    }

    override fun forgetPendingOnSessionEnd() {
        calls += "forget"
        inner.forgetPendingOnSessionEnd()
    }

    override fun keepCountingPending() {
        calls += "keep"
        inner.keepCountingPending()
    }
}

/** The position in [log] of each request of [route], in order. */
internal fun List<String>.positionsOf(route: String): List<Int> = indices.filter { this[it] == route }
