// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api

import dev.vladleesi.braindanceapp.logger.BLogger
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging

internal actual fun HttpClientConfig<*>.installHttpLogging() {
    install(Logging) {
        level = LogLevel.INFO
        logger =
            object : Logger {
                override fun log(message: String) {
                    BLogger.debug(tag = "HTTP Client", message = message)
                }
            }
    }
}
