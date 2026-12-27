// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.coroutines.flow.Flow

/**
 * The platform's word on the default network. It only speeds sync up after a failure to reach the server: it never
 * decides whether a run starts, because a network that says it is up may not carry a request, and one that says it is
 * down may.
 */
internal fun interface NetworkSignal {
    /**
     * The state now, on collection, and every change after. Cancelling the collection stops the platform's monitor.
     * It may complete, or throw, when the platform cannot watch the network, and sync then runs as if there were no
     * signal.
     */
    fun states(): Flow<NetworkState>
}
