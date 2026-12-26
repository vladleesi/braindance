// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

/** Apps sign in natively; nothing returns through an address. */
actual fun consumeBrowserAuthReturn(): BrowserAuthReturn? = null

/** Apps leave nothing waiting in a cache. */
actual fun onBrowserPageRestored(onRestored: () -> Unit): () -> Unit = {}
