// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.profile_settings
import org.jetbrains.compose.resources.stringResource

/** The page a deeper page belongs to: its [name], which the running head shows, and how to [open] it. */
@Immutable
internal class PageAbove(
    val name: String,
    val open: () -> Unit,
)

/** Settings, for its own parts: back to it when it is the screen under this one, or else on top. */
@Composable
internal fun rememberSettingsAbove(): PageAbove {
    val navigator = LocalNavigator.current
    val name = stringResource(Res.string.profile_settings)
    return remember(navigator, name) { PageAbove(name) { navigator.open(ProfileRoute) } }
}

/** The main page of the tab this page was opened in, such as Home or Discover. */
@Composable
internal fun rememberTabAbove(): PageAbove? {
    val navigator = LocalNavigator.current
    val tab = navigator.state.topLevelRoute as? BottomBarRoute ?: return null
    val name = stringResource(tab.label)
    return remember(navigator, tab, name) { PageAbove(name) { navigator.selectTab(tab) } }
}
