// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The status bar draws over every screen with no background of its own, so its icons follow what lies under them.
 * The theme's icons suit the page. A screen that draws dark art under the status bar, such as a hero, asks for light
 * icons while the art is there, and the app's root passes [overDarkArt] on to the host, which colors the icons.
 */
@Stable
internal class StatusBarIcons {
    // One entry for each screen asking, so a screen that leaves during a transition keeps no other screen's icons.
    private val requests = mutableStateSetOf<Any>()

    /** Whether a screen on show has dark art under the status bar. */
    val overDarkArt: Boolean
        get() = requests.isNotEmpty()

    internal fun add(request: Any) {
        requests.add(request)
    }

    internal fun remove(request: Any) {
        requests.remove(request)
    }
}

internal val LocalStatusBarIcons = staticCompositionLocalOf<StatusBarIcons?> { null }

/** Asks for light status bar icons while [overDarkArt] holds and this stays in the composition. */
@Composable
internal fun LightStatusBarIcons(overDarkArt: Boolean) {
    val icons = LocalStatusBarIcons.current ?: return
    if (!overDarkArt) return
    DisposableEffect(icons) {
        val request = Any()
        icons.add(request)
        onDispose { icons.remove(request) }
    }
}
