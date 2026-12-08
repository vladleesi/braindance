// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod
import dev.vladleesi.braindanceapp.data.auth.secondFactorMethod
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute

/** How a browser came back from a provider, or from connecting one to the account. */
sealed interface BrowserAuthReturn {
    /** Back at `/sign-in?complete=1`: the refresh cookie is set. */
    data object Completed : BrowserAuthReturn

    /**
     * Back at `/?mfa_required=1&mfa_methods=…`: a cookie holds the pending sign-in, which needs a second factor. The
     * [methods] come from the address and only decide which buttons show. The cookie and the backend decide what works.
     */
    data class SecondFactor(
        val methods: Set<SecondFactorMethod>,
    ) : BrowserAuthReturn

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

/** What a sign-in offers when the address names no usable method: the two every account with a second factor has. */
internal val DefaultSecondFactorMethods = setOf(SecondFactorMethod.AuthenticatorApp, SecondFactorMethod.RecoveryCode)

/** The longest `mfa_methods` value read. The three names with commas take 20, so anything longer is not ours. */
private const val MAX_METHODS_LENGTH = 64

/**
 * The methods named by the `mfa_methods` value (`otp,recovery,passkey`). Names match exactly, as in the backend's JSON
 * `methods`, unknown ones are ignored and repeats collapse. A missing, empty, unusable, or oversized value gives
 * [DefaultSecondFactorMethods]. The result is only a hint for which buttons to show.
 */
internal fun parseSecondFactorMethods(value: String?): Set<SecondFactorMethod> {
    if (value == null || value.length > MAX_METHODS_LENGTH) return DefaultSecondFactorMethods
    return value
        .split(',')
        .mapNotNull(::secondFactorMethod)
        .sortedBy { it.ordinal }
        .toSet()
        .ifEmpty { DefaultSecondFactorMethods }
}

/**
 * The methods this platform can show. Without passkey support the passkey goes, so a hand-edited address cannot open a
 * step that leads nowhere. When nothing is left, the app and recovery codes, which a sign-in that needs a second factor
 * always has, are offered. A platform with passkeys shows [this] unchanged.
 */
internal fun Set<SecondFactorMethod>.usableWith(passkeysSupported: Boolean): Set<SecondFactorMethod> =
    if (passkeysSupported) this else (this - SecondFactorMethod.Passkey).ifEmpty { DefaultSecondFactorMethods }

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
