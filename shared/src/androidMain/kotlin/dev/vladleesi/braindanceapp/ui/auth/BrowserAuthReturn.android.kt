// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

/** Apps sign in natively; nothing returns through an address. */
internal actual fun consumeBrowserAuthReturn(): BrowserAuthReturn? = null

/** Apps leave nothing waiting in a cache. */
internal actual fun onBrowserPageRestored(onRestored: () -> Unit): () -> Unit = {}
