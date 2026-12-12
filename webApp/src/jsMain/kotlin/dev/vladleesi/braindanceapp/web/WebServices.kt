// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.navigation.BrowserReturnPath
import dev.vladleesi.braindanceapp.ui.auth.BrowserCredentials
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import dev.vladleesi.braindanceapp.ui.auth.onBrowserPageRestored
import kotlinx.browser.window
import org.w3c.dom.Storage

/** A small key-value store for preferences. Reads of a blocked store give null, and writes to it are dropped. */
internal interface PreferenceStorage {
    fun get(key: String): String?

    fun set(
        key: String,
        value: String,
    )

    fun remove(key: String)
}

/** The browser's `localStorage`. Private modes and embedded frames can block it; preferences then last for the page. */
internal object BrowserPreferenceStorage : PreferenceStorage {
    override fun get(key: String): String? = storage { it.getItem(key) }

    override fun set(
        key: String,
        value: String,
    ) {
        storage { it.setItem(key, value) }
    }

    override fun remove(key: String) {
        storage { it.removeItem(key) }
    }

    private fun <T> storage(block: (Storage) -> T): T? =
        runCatching { block(window.localStorage) }
            .onFailure { BLogger.warning(throwable = it, message = "Preferences will not be remembered") }
            .getOrNull()
}

/**
 * The browser around the facade: passkeys and provider redirects, the page to return to after a provider, the back and
 * forward cache, preference storage, and the origin the page runs at. Tests replace any of them.
 */
internal class WebServices(
    val credentials: PlatformCredentials = BrowserCredentials(),
    val returnPath: BrowserReturnPath = BrowserReturnPath(),
    /** Calls the listener when the browser shows the page again from its cache; returns what stops listening. */
    val onPageRestored: (() -> Unit) -> () -> Unit = ::onBrowserPageRestored,
    val preferences: PreferenceStorage = BrowserPreferenceStorage,
    val pageOrigin: String = window.location.origin,
)
