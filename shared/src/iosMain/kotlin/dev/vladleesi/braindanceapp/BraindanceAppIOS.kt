// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp

import androidx.compose.ui.window.ComposeUIViewController
import dev.vladleesi.braindanceapp.data.config.AppEnvironment
import dev.vladleesi.braindanceapp.koin.initKoin
import dev.vladleesi.braindanceapp.navigation.AppLinkInbox
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform

// The app has a single scene, so one inbox serves its only view controller.
private val appLinks = AppLinkInbox()

@OptIn(ExperimentalNativeApi::class)
fun mainViewController(onThemeOverrideChanged: (Boolean?) -> Unit): UIViewController =
    ComposeUIViewController(configure = {
        initKoin(environment = iosEnvironment(), isDebugBuild = Platform.isDebugBinary)
    }) {
        BraindanceApp(appLinks = appLinks, onThemeOverrideChanged = onThemeOverrideChanged)
    }

/**
 * Opens the screen of a Universal Link to the Web app that iOS handed to the app, whether it launched the app or
 * reached it while running. Links this app does not serve are ignored.
 */
fun openAppLink(url: String) {
    appLinks.open(url)
}

/** Debug builds (the Xcode Debug configuration links the debug framework) use staging; Release uses production. */
@OptIn(ExperimentalNativeApi::class)
private fun iosEnvironment(): AppEnvironment =
    if (Platform.isDebugBinary) AppEnvironment.Staging else AppEnvironment.Production
