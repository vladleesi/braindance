// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.BrowserTokenStore
import dev.vladleesi.braindanceapp.data.auth.SignedInMarker
import dev.vladleesi.braindanceapp.navigation.BrowserReturnPath
import dev.vladleesi.braindanceapp.ui.auth.BrowserCredentials
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import dev.vladleesi.braindanceapp.ui.auth.onBrowserPageRestored
import kotlinx.browser.window

/**
 * The browser around the facade: passkeys and provider redirects, the page to return to after a provider, what the
 * browser remembers about being signed in, and the origin the page runs at. Tests replace any of them. What only the
 * web needs, such as the back and forward cache and the look preferences, is TypeScript.
 */
internal class WebServices(
    val credentials: PlatformCredentials = BrowserCredentials(),
    val returnPath: BrowserReturnPath = BrowserReturnPath(),
    /** Calls the listener when the browser shows the page again from its cache; returns what stops listening. */
    val onPageRestored: (() -> Unit) -> () -> Unit = ::onBrowserPageRestored,
    /** What the browser remembers about being signed in, to tell a restored page that its account is gone. */
    val signedInMarker: () -> SignedInMarker = BrowserTokenStore::signedInMarker,
    val pageOrigin: String = window.location.origin,
)
