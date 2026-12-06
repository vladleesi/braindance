// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import kotlinx.browser.window
import org.w3c.dom.url.URL

private const val MFA_REQUIRED = "mfa_required"
private const val AUTH_ERROR = "auth_error"
private const val COMPLETE = "complete"

/** Reads the return marker from the query, then drops it from the address without a reload. */
internal actual fun consumeBrowserAuthReturn(): BrowserAuthReturn? {
    val url = URL(window.location.href)
    val params = url.searchParams
    val authError = params.get(AUTH_ERROR)
    val marker =
        when {
            params.get(MFA_REQUIRED) == "1" -> BrowserAuthReturn.SecondFactor
            authError != null -> BrowserAuthReturn.Failed(AuthProblem.fromWebSignInError(authError))
            url.pathname == "/sign-in" && params.get(COMPLETE) == "1" -> BrowserAuthReturn.Completed
            else -> return null
        }
    listOf(MFA_REQUIRED, COMPLETE, AUTH_ERROR).forEach(params::delete)
    window.history.replaceState(window.history.state, "", url.pathname + url.search + url.hash)
    return marker
}
