// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api

import io.ktor.client.HttpClientConfig

/** Nothing to install: the browser's network tools show every request, and the logging code would ship to players. */
internal actual fun HttpClientConfig<*>.installHttpLogging() = Unit
