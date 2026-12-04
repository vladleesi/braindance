// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import kotlinx.browser.window
import org.w3c.dom.url.URL

/** Reads `complete` or `mfa_required` from the query, then drops it from the address without a reload. */
internal actual fun consumeBrowserAuthReturn(): BrowserAuthReturn? {
    val url = URL(window.location.href)
    val marker =
        when {
            url.searchParams.get("mfa_required") == "1" -> BrowserAuthReturn.SecondFactor
            url.pathname == "/sign-in" && url.searchParams.get("complete") == "1" -> BrowserAuthReturn.Completed
            else -> return null
        }
    url.searchParams.delete("mfa_required")
    url.searchParams.delete("complete")
    window.history.replaceState(window.history.state, "", url.pathname + url.search + url.hash)
    return marker
}
