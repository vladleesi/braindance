// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute

/** How a browser came back from a provider, or from connecting one to the account. */
sealed interface BrowserAuthReturn {
    /** Back at `/sign-in?complete=1`: the refresh cookie is set. */
    data object Completed : BrowserAuthReturn

    /** Back at `/?mfa_required=1`: a cookie holds the pending sign-in, which needs a second factor. */
    data object SecondFactor : BrowserAuthReturn

    /** Back at `/?auth_error=…`: the backend could not finish the sign-in. */
    data class Failed(
        val problem: AuthProblem,
    ) : BrowserAuthReturn

    /** Back at `/account?linked=…` or `/account?link_error=…`: the Account page shows how connecting ended. */
    sealed interface AccountReturn : BrowserAuthReturn {
        data class Linked(
            val provider: String,
        ) : AccountReturn

        data class LinkFailed(
            val problem: AuthProblem,
        ) : AccountReturn
    }
}

/** Reads and removes the return marker from the address once. Null outside browsers or without a marker. */
internal expect fun consumeBrowserAuthReturn(): BrowserAuthReturn?

/** The marker the next sign-in screen starts from; read once. */
object PendingBrowserAuthReturn {
    var value: BrowserAuthReturn? = null

    fun take(): BrowserAuthReturn? = value.also { value = null }
}

/** The marker the Account page starts from after connecting a provider in the browser. Read once. */
object PendingAccountReturn {
    var value: BrowserAuthReturn.AccountReturn? = null

    fun take(): BrowserAuthReturn.AccountReturn? = value.also { value = null }
}

/**
 * Opens sign-in to finish what the provider started, or hands the Account page the result of connecting one (which
 * needs no navigation: the address already is the page). The marker is read while composing, before any effect runs:
 * `BrowserHistorySync` rewrites the address to the route's path when its effects start, which drops the query. Call it
 * before the navigation graph, so a sign-in screen restored at the return address finds the marker waiting.
 */
@Composable
internal fun BrowserAuthReturnHandler(navigator: Navigator) {
    val marker = remember { consumeBrowserAuthReturn()?.also(::holdForItsScreen) }
    LaunchedEffect(marker) {
        if (marker != null && marker !is BrowserAuthReturn.AccountReturn) navigator.navigate(SignInRoute)
    }
}

/** Leaves the marker for the screen that takes it: Account for a connect result, else sign-in. */
private fun holdForItsScreen(marker: BrowserAuthReturn) {
    when (marker) {
        is BrowserAuthReturn.AccountReturn -> PendingAccountReturn.value = marker
        else -> PendingBrowserAuthReturn.value = marker
    }
}

/** Where a browser sign-in comes back to; the marker makes this page finish it. */
const val BROWSER_SIGN_IN_RETURN = "/sign-in?complete=1"

/**
 * Calls [onRestored] when a browser shows this page again from its back/forward cache, such as after Back from a
 * provider's page that the app had sent it to. The page then is exactly as it was left, still waiting for a redirect
 * that is not coming. Returns what stops listening. Apps never leave through a redirect, so they restore nothing.
 */
internal expect fun onBrowserPageRestored(onRestored: () -> Unit): () -> Unit

/** Runs [onRestored] for as long as this composition is on screen. */
@Composable
internal fun BrowserPageRestoredEffect(onRestored: () -> Unit) {
    val latest = rememberUpdatedState(onRestored)
    DisposableEffect(Unit) {
        val stop = onBrowserPageRestored { latest.value() }
        onDispose(stop)
    }
}
