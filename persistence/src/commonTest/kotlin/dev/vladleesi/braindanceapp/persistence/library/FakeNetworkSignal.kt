// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/**
 * The platform's signal, driven by a test. A collection starts with the state now and follows every change, as the real
 * signals do. It counts collections and cancellations, so that a test can see when the repository watches the network
 * and when it stops, and it can throw at collection.
 */
internal class FakeNetworkSignal : NetworkSignal {
    private val state = MutableStateFlow(NetworkState(usable = true, identity = WIFI))

    /** How many collections began, and how many ended by cancellation or completion. */
    var collections = 0
        private set
    var endings = 0
        private set

    /** The collections running now. */
    val active: Int get() = collections - endings

    /** While set, a collection throws it at once, as a platform that cannot watch the network would. */
    var failure: Throwable? = null

    override fun states(): Flow<NetworkState> =
        flow {
            collections += 1
            try {
                failure?.let { throw it }
                emitAll(state)
            } finally {
                endings += 1
            }
        }

    fun comeUp(identity: String = WIFI) {
        state.value = NetworkState(usable = true, identity = identity)
    }

    fun goDown() {
        state.value = NetworkState(usable = false)
    }

    companion object {
        const val WIFI = "wifi"
        const val CELLULAR = "cellular"
    }
}
