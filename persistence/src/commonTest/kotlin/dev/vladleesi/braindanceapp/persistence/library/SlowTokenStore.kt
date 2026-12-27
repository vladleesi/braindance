// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlin.time.Duration

/**
 * A token store that can be slow: a read takes [readDelay] of virtual time, as a Keystore that is slow to answer does,
 * and clearing waits for [clearGate], as a write to a disk that is busy does.
 */
internal class SlowTokenStore : MemoryTokenStore() {
    var readDelay: Duration = Duration.ZERO
    var clearGate: CompletableDeferred<Unit>? = null

    override suspend fun read() = super.read().also { delay(readDelay) }

    override suspend fun clear() {
        clearGate?.await()
        super.clear()
    }
}
