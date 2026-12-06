// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute

/** How a browser came back from a provider. */
sealed interface BrowserAuthReturn {
    /** Back at `/sign-in?complete=1`: the refresh cookie is set. */
    data object Completed : BrowserAuthReturn

    /** Back at `/?mfa_required=1`: a cookie holds the pending sign-in, which needs a second factor. */
    data object SecondFactor : BrowserAuthReturn

    /** Back at `/?auth_error=…`: the backend could not finish the sign-in. */
    data class Failed(
        val problem: AuthProblem,
    ) : BrowserAuthReturn
}

/** Reads and removes the return marker from the address once. Null outside browsers or without a marker. */
internal expect fun consumeBrowserAuthReturn(): BrowserAuthReturn?

/** The marker the next sign-in screen starts from; read once. */
object PendingBrowserAuthReturn {
    var value: BrowserAuthReturn? = null

    fun take(): BrowserAuthReturn? = value.also { value = null }
}

/** Opens sign-in to finish what the provider started. */
@Composable
internal fun BrowserAuthReturnHandler(navigator: Navigator) {
    LaunchedEffect(Unit) {
        val marker = consumeBrowserAuthReturn() ?: return@LaunchedEffect
        PendingBrowserAuthReturn.value = marker
        navigator.navigate(SignInRoute)
    }
}

/** Where a browser sign-in comes back to; the marker makes this page finish it. */
const val BROWSER_SIGN_IN_RETURN = "/sign-in?complete=1"
