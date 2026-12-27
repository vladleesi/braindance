// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import android.content.ActivityNotFoundException
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import dev.vladleesi.braindanceapp.logger.BLogger

/** A Custom Tab, which opens in the default browser by itself when that browser has no Custom Tabs. */
@Composable
internal actual fun rememberSystemInAppBrowser(): (url: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { url ->
            try {
                CustomTabsIntent
                    .Builder()
                    .setShowTitle(true)
                    .build()
                    .launchUrl(context, url.toUri())
            } catch (e: ActivityNotFoundException) {
                BLogger.warning(throwable = e, message = "No browser can open the Web app's page")
            }
        }
    }
}
