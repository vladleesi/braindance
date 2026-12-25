// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import androidx.compose.ui.platform.UriHandler
import dev.vladleesi.braindanceapp.logger.BLogger

/** Opens [url] in the system handler; a link no installed app can open is logged instead of crashing the app. */
fun UriHandler.openExternalUrl(url: String) {
    try {
        openUri(url)
    } catch (e: IllegalArgumentException) {
        BLogger.warning(throwable = e, message = "No app can open the external link")
    }
}
