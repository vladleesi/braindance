// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.utils.toSafeExternalUrl

/**
 * Opens one of the Web app's own pages over the app in the system's in-app browser: a Custom Tab on Android and
 * Safari's view controller on iOS. The apps show the pages they do not draw, such as About and the changelog, this way,
 * so people stay in the app. Only a safe `https` address opens (`toSafeExternalUrl`), since Safari's view controller
 * stops the app on any other scheme. Anything else is logged and opens nothing.
 */
@Composable
internal fun rememberInAppBrowser(): (url: String) -> Unit {
    val present = rememberSystemInAppBrowser()
    return remember(present) {
        { url ->
            val safeUrl = url.toSafeExternalUrl()
            if (safeUrl == null) {
                BLogger.warning(message = "The in-app browser opens only https addresses")
            } else {
                present(safeUrl)
            }
        }
    }
}

/** Presents [url], an address `toSafeExternalUrl` allows, in the platform's in-app browser. */
@Composable
internal expect fun rememberSystemInAppBrowser(): (url: String) -> Unit
