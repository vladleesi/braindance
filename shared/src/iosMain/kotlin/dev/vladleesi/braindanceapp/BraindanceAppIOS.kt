// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp

import androidx.compose.ui.window.ComposeUIViewController
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.koin.initKoin
import dev.vladleesi.braindanceapp.navigation.AppLinkInbox
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import kotlin.native.ref.WeakReference

// The app has a single scene, so one inbox serves its only view controller.
private val appLinks = AppLinkInbox()

/**
 * The app's view controller. The app draws under the status bar, and the returned controller colors its icons and
 * sets the system's theme as the app asks.
 */
@OptIn(ExperimentalNativeApi::class)
fun mainViewController(): UIViewController {
    // The host holds the app's controller, so the app reaches the host weakly to keep them from holding each other.
    var host: WeakReference<SystemAppearanceHost>? = null
    val app =
        ComposeUIViewController(configure = {
            initKoin(endpoints = AppEndpoints.fromBuild, isDebugBuild = Platform.isDebugBinary)
        }) {
            BraindanceApp(
                appLinks = appLinks,
                onThemeOverrideChanged = { light -> host?.value?.lightOverride = light },
                onLightStatusBarIconsChanged = { light -> host?.value?.lightIcons = light },
            )
        }
    return SystemAppearanceHost(content = app).also { host = WeakReference(it) }
}

/**
 * Opens the screen of a Universal Link to the Web app that iOS handed to the app, whether it launched the app or
 * reached it while running. Links this app does not serve are ignored.
 */
fun openAppLink(url: String) {
    appLinks.open(url)
}
