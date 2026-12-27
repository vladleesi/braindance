// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import dev.vladleesi.braindanceapp.logger.BLogger
import platform.Foundation.NSURL
import platform.SafariServices.SFSafariViewController

/** Safari's view controller, presented over the app's own. */
@Composable
internal actual fun rememberSystemInAppBrowser(): (url: String) -> Unit {
    val viewController = LocalUIViewController.current
    return remember(viewController) {
        { url ->
            val address = NSURL.URLWithString(url)
            if (address == null) {
                BLogger.warning(message = "The Web app's page has no valid address")
            } else {
                viewController.presentViewController(
                    SFSafariViewController(uRL = address),
                    animated = true,
                    completion = null,
                )
            }
        }
    }
}
