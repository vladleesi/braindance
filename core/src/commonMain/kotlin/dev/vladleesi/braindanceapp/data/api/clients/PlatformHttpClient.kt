// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api.clients

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/**
 * Builds a client on the platform's own engine. Android's engine shares one connection pool between the API and the
 * image downloads, so the app can drop its idle connections when it returns from the background.
 */
internal expect fun createPlatformHttpClient(config: HttpClientConfig<*>.() -> Unit): HttpClient
