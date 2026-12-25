// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import dev.vladleesi.braindanceapp.data.api.clients.createPlatformHttpClient
import dev.vladleesi.braindanceapp.data.api.retryConfig
import dev.vladleesi.braindanceapp.data.api.timeoutConfig
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine

/**
 * Image downloads use the same per-attempt timeout and bounded retries as backend requests, so a stalled image cannot
 * load indefinitely. [engine] is null in the app, which selects the platform engine.
 */
fun imageHttpClient(engine: HttpClientEngine? = null): HttpClient {
    val config: HttpClientConfig<*>.() -> Unit = {
        retryConfig()
        timeoutConfig()
    }
    return if (engine == null) createPlatformHttpClient(config) else HttpClient(engine, config)
}
