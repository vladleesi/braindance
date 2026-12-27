// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api.clients

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import kotlin.concurrent.thread

/**
 * Each client gets its own OkHttp dispatcher, so closing one Ktor client never shuts down the threads of another, and
 * all clients share the one connection pool that [AndroidConnections] owns.
 */
internal actual fun createPlatformHttpClient(config: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(OkHttp) {
        engine { preconfigured = AndroidConnections.newClient() }
        config()
    }

/**
 * The connections of the API and image clients on Android. A connection that was idle while the app was in the
 * background can be dead on the phone's side after the process was frozen or the network changed, and a request that
 * reuses it only fails after its timeout. So the app drops its idle connections when it comes back ([evictIdle]), and
 * the next request opens a fresh one.
 *
 * Ownership: this object owns the one shared [ConnectionPool]. Every client created here owns its own [Dispatcher].
 */
object AndroidConnections {
    internal val pool: ConnectionPool by lazy { ConnectionPool() }

    /** A client with its own dispatcher and the shared pool. */
    internal fun newClient(): OkHttpClient =
        OkHttpClient
            .Builder()
            .connectionPool(pool)
            .dispatcher(Dispatcher())
            .build()

    /** Closes idle pooled connections. Calls in flight are left alone. Closing sockets is done off the main thread. */
    fun evictIdle() {
        thread(name = "evict-idle-connections") { pool.evictAll() }
    }
}
