// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.coroutines.flow.Flow

/**
 * Whether the device has a network that can carry a request now, and which one. [identity] names the default network
 * (an Android network, an iOS interface type) and is null when there is none: a change from one identity to another
 * while connected is a switch, such as Wi-Fi to cellular, after which a connection that was kept open may be dead.
 */
internal data class NetworkState(
    val usable: Boolean,
    val identity: String? = null,
)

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
