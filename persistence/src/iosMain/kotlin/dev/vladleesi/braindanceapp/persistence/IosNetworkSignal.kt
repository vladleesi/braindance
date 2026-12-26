// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import dev.vladleesi.braindanceapp.persistence.library.NetworkSignal
import dev.vladleesi.braindanceapp.persistence.library.NetworkState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import platform.Network.nw_interface_type_cellular
import platform.Network.nw_interface_type_wifi
import platform.Network.nw_interface_type_wired
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_cancel
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_cancel_handler
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.Network.nw_path_t
import platform.Network.nw_path_uses_interface_type
import platform.darwin.dispatch_queue_create

/**
 * The default network, as the system's path monitor reports it. A path is usable when it is satisfied, and its identity
 * is the kind of interface it uses, so a switch from Wi-Fi to cellular is a change. A monitor cannot be started again
 * after it is cancelled, so every collection makes its own, and cancelling the collection cancels it. A path that is
 * only satisfiable on demand, such as a VPN that has not connected, counts as unusable. The monitor needs no permission
 * and shows no prompt.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosNetworkSignal(
    /** Told when a monitor has really stopped, which the system reports after it was cancelled. Tests wait for it. */
    private val onStopped: () -> Unit = {},
) : NetworkSignal {
    override fun states(): Flow<NetworkState> =
        callbackFlow {
            val monitor = nw_path_monitor_create()
            nw_path_monitor_set_queue(monitor, dispatch_queue_create("braindance.network", null))
            nw_path_monitor_set_update_handler(monitor) { path -> trySend(stateOf(path)) }
            // The system ends a monitor by itself in a few cases: the flow ends with it.
            nw_path_monitor_set_cancel_handler(monitor) {
                onStopped()
                channel.close()
            }
            nw_path_monitor_start(monitor)
            awaitClose { nw_path_monitor_cancel(monitor) }
        }

    private fun stateOf(path: nw_path_t): NetworkState {
        val usable = nw_path_get_status(path) == nw_path_status_satisfied
        val identity =
            when {
                !usable -> null
                nw_path_uses_interface_type(path, nw_interface_type_wifi) -> "wifi"
                nw_path_uses_interface_type(path, nw_interface_type_cellular) -> "cellular"
                nw_path_uses_interface_type(path, nw_interface_type_wired) -> "wired"
                else -> "other"
            }
        return NetworkState(usable, identity)
    }
}
