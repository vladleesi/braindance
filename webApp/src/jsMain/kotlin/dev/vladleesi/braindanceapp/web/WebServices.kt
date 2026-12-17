// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.BrowserTokenStore
import dev.vladleesi.braindanceapp.data.auth.SignedInMarker
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.navigation.BrowserReturnPath
import dev.vladleesi.braindanceapp.ui.auth.BrowserCredentials
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import dev.vladleesi.braindanceapp.ui.auth.onBrowserPageRestored
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Document
import org.w3c.dom.HTMLElement
import org.w3c.dom.Storage
import org.w3c.dom.events.Event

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
 * The page's life in the browser's back and forward cache, and its visibility. A page that goes into the cache is
 * frozen as it is, and Chrome paints it again on Back before any code of it runs.
 */
internal interface PageCache {
    /**
     * Calls [onHide] when the page is hidden and [onShow] when it is shown, each with whether the page goes to or comes
     * from the cache. Calls [onResume] when the page becomes visible or takes focus again, which a browser that sends
     * no `pageshow` after it kept the page may be the only sign of. Returns what stops listening.
     */
    fun listen(
        onHide: (persisted: Boolean) -> Unit,
        onShow: (persisted: Boolean) -> Unit,
        onResume: () -> Unit,
    ): () -> Unit

    /** Hides or shows everything on the page. */
    fun setHidden(hidden: Boolean)

    /** Runs [action] once after [delayMillis]. */
    fun later(
        delayMillis: Int,
        action: () -> Unit,
    )
}

/**
 * The browser's own. The page is hidden through CSSOM (`style.visibility`), which a content security policy without
 * `unsafe-inline` for styles still allows, unlike a `style` attribute or a style element.
 */
internal object BrowserPageCache : PageCache {
    override fun listen(
        onHide: (persisted: Boolean) -> Unit,
        onShow: (persisted: Boolean) -> Unit,
        onResume: () -> Unit,
    ): () -> Unit {
        val hide: (Event) -> Unit = { event -> onHide(event.isPersisted()) }
        val show: (Event) -> Unit = { event -> onShow(event.isPersisted()) }
        val visible: (Event) -> Unit = { if (document.isVisible()) onResume() }
        val focused: (Event) -> Unit = { onResume() }
        window.addEventListener("pagehide", hide)
        window.addEventListener("pageshow", show)
        document.addEventListener("visibilitychange", visible)
        window.addEventListener("focus", focused)
        return {
            window.removeEventListener("pagehide", hide)
            window.removeEventListener("pageshow", show)
            document.removeEventListener("visibilitychange", visible)
            window.removeEventListener("focus", focused)
        }
    }

    override fun setHidden(hidden: Boolean) {
        val root = document.documentElement as? HTMLElement ?: return
        if (hidden) {
            root.style.visibility = "hidden"
        } else {
            root.style.removeProperty("visibility")
            // Leaves the page as it was before: no empty style attribute behind.
            if (root.getAttribute("style").isNullOrEmpty()) root.removeAttribute("style")
        }
    }

    override fun later(
        delayMillis: Int,
        action: () -> Unit,
    ) {
        window.setTimeout(action, delayMillis)
    }

    private fun Event.isPersisted(): Boolean = asDynamic().persisted == true

    private fun Document.isVisible(): Boolean = asDynamic().visibilityState == "visible"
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
    /** Hides a page that goes into the back and forward cache while an account is signed in, and shows it again. */
    val pageCache: PageCache = BrowserPageCache,
    /** What the browser remembers about being signed in, to tell a restored page that its account is gone. */
    val signedInMarker: () -> SignedInMarker = BrowserTokenStore::signedInMarker,
    /** Loads the page again from the server, leaving nothing of the old page in memory. */
    val reloadPage: () -> Unit = { window.location.reload() },
    val preferences: PreferenceStorage = BrowserPreferenceStorage,
    val pageOrigin: String = window.location.origin,
)
