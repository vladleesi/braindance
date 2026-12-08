// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import kotlinx.browser.window
import org.w3c.dom.events.Event
import org.w3c.dom.url.URL

private const val MFA_REQUIRED = "mfa_required"
private const val MFA_METHODS = "mfa_methods"
private const val AUTH_ERROR = "auth_error"
private const val COMPLETE = "complete"
private const val LINKED = "linked"
private const val LINK_ERROR = "link_error"
private const val ACCOUNT_PATH = "/account"

/**
 * Reads the return marker from the query, then drops it from the address without a reload. Sign-in markers are read
 * anywhere. The connect markers (`linked`, `link_error`) are read only on the Account page, which they return to.
 */
internal actual fun consumeBrowserAuthReturn(): BrowserAuthReturn? = consumeBrowserAuthReturn(URL(window.location.href))

internal fun consumeBrowserAuthReturn(url: URL): BrowserAuthReturn? {
    val params = url.searchParams
    val authError = params.get(AUTH_ERROR)
    val onAccount = url.pathname == ACCOUNT_PATH
    val linked = params.get(LINKED).takeIf { onAccount }
    val linkError = params.get(LINK_ERROR).takeIf { onAccount }
    val secondFactor = params.get(MFA_REQUIRED) == "1"
    val methods = parseSecondFactorMethods(params.get(MFA_METHODS))
    val marker =
        when {
            secondFactor -> BrowserAuthReturn.SecondFactor(methods)
            authError != null -> BrowserAuthReturn.Failed(AuthProblem.fromWebSignInError(authError))
            url.pathname == "/sign-in" && params.get(COMPLETE) == "1" -> BrowserAuthReturn.Completed
            linkError != null -> BrowserAuthReturn.AccountReturn.LinkFailed(AuthProblem.fromWebLinkError(linkError))
            linked != null -> BrowserAuthReturn.AccountReturn.Linked(linked)
            else -> return null
        }
    listOf(MFA_REQUIRED, COMPLETE, AUTH_ERROR, LINKED, LINK_ERROR).forEach(params::delete)
    // The methods belong to the second-factor marker: without it they are not ours and stay.
    if (marker is BrowserAuthReturn.SecondFactor) params.delete(MFA_METHODS)
    window.history.replaceState(window.history.state, "", url.pathname + url.search + url.hash)
    return marker
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun isFromPageCache(event: Event): Boolean = js("event.persisted === true")

/** Listens for `pageshow` with `persisted`, which the browser sends when it restores the page from its cache. */
internal actual fun onBrowserPageRestored(onRestored: () -> Unit): () -> Unit {
    val listener: (Event) -> Unit = { event -> if (isFromPageCache(event)) onRestored() }
    window.addEventListener("pageshow", listener)
    return { window.removeEventListener("pageshow", listener) }
}
