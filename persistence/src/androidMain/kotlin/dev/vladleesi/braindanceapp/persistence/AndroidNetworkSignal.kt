// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import dev.vladleesi.braindanceapp.data.api.clients.AndroidConnections
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.persistence.library.NetworkSignal
import dev.vladleesi.braindanceapp.persistence.library.NetworkState
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * The default network, as Android's connectivity service reports it. A network is usable once the system has validated
 * that it reaches the internet, which is what a request needs, and it is unusable when the default network is lost.
 * Registering needs `ACCESS_NETWORK_STATE`, which this module's manifest declares, and a registration never outlives
 * its collection: Android refuses an app that holds about a hundred, and a leaked one would keep the process's
 * callbacks.
 *
 * When the network comes back, or the default one is another network, the idle connections are dropped before the state
 * is delivered: a connection kept open across a switch can be dead on the phone's side, and a request that reuses it
 * only fails after its timeout. [evictIdle] runs off the main thread, so the retry that follows a second or more later
 * finds it done.
 */
internal class AndroidNetworkSignal(
    private val context: Context,
    private val evictIdle: () -> Unit = AndroidConnections::evictIdle,
) : NetworkSignal {
    override fun states(): Flow<NetworkState> =
        callbackFlow {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val lock = Any()
            var last: NetworkState? = null

            fun deliver(state: NetworkState) {
                val before = synchronized(lock) { last.also { last = state } }
                if (state.usable && (before?.usable != true || before.identity != state.identity)) evictIdle()
                trySend(state)
            }
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        // Before Android 8, onCapabilitiesChanged does not follow onAvailable, so without this
                        // the first state would never arrive and sync would wait for a network change that may not
                        // come.
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) return
                        manager.getNetworkCapabilities(network)?.let { onCapabilitiesChanged(network, it) }
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) {
                        val usable =
                            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                        deliver(NetworkState(usable, network.networkHandle.toString()))
                    }

                    override fun onLost(network: Network) = deliver(NetworkState(usable = false))
                }
            val registered =
                try {
                    manager.registerDefaultNetworkCallback(callback)
                    true
                } catch (
                    @Suppress("TooGenericExceptionCaught") error: RuntimeException,
                ) {
                    // A missing permission, or the system's limit on callbacks: sync goes on without the signal.
                    BLogger.warning(message = "The network could not be watched: ${error::class.simpleName}")
                    false
                }
            if (!registered) {
                close()
                return@callbackFlow
            }
            awaitClose {
                try {
                    manager.unregisterNetworkCallback(callback)
                } catch (
                    @Suppress("TooGenericExceptionCaught") error: RuntimeException,
                ) {
                    BLogger.warning(message = "The network callback could not be removed: ${error::class.simpleName}")
                }
            }
        }
}
