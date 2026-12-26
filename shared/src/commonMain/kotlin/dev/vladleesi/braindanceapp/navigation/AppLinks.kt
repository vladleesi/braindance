// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * The screen a link to this environment's Web app ([webOrigin], from AppEndpoints) opens, or null for anything else.
 * Only `https` links to that origin itself count, so the staging app ignores production links and the store app
 * ignores staging links: no other scheme, host, port, or user information. The path is read as the web app reads its
 * address ([appLinkPage]), so a link opens the same screen in every app. A query or fragment is ignored. The link is
 * only ever turned into a route, never opened or followed.
 */
fun appLinkRoute(
    url: String?,
    webOrigin: String,
): NavKey? = appLinkPage(url, webOrigin)?.toRoute()

/**
 * Links to the Web app that the system handed to a running app, such as an App Link on Android or a Universal Link
 * on iOS. The host passes them to [open]; [BraindanceApp][dev.vladleesi.braindanceapp.BraindanceApp] opens each one
 * once. A link that arrives before the app's screen is composed waits for it; of several waiting links, only the
 * newest is opened, as the user last asked for it.
 */
class AppLinkInbox {
    private val links = Channel<String>(Channel.CONFLATED)

    internal val received: Flow<String> = links.receiveAsFlow()

    fun open(url: String) {
        links.trySend(url)
    }
}

/**
 * Opens each link from [inbox] with [Navigator.openLink]: a tab's link switches to that tab, and any other screen
 * opens on top of the current tab. Links this app does not serve leave the current screen as it is.
 */
@Composable
internal fun AppLinkHandler(
    inbox: AppLinkInbox?,
    navigator: Navigator,
    webOrigin: String,
) {
    inbox ?: return
    LaunchedEffect(inbox, navigator, webOrigin) {
        inbox.received.collect { url ->
            appLinkRoute(url, webOrigin)?.let(navigator::openLink)
        }
    }
}
