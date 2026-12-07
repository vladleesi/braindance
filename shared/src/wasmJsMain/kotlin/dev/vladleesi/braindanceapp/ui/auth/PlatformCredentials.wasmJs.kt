// SPDX-License-Identifier: MPL-2.0

@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import dev.vladleesi.braindanceapp.data.auth.isProviderSignInUrl
import kotlinx.browser.window
import kotlinx.coroutines.await
import kotlin.js.Promise

@Composable
internal actual fun rememberPlatformCredentials(): PlatformCredentials = remember { BrowserCredentials() }

/**
 * Browsers sign in with Google through the backend's redirect flow, and use passkeys through `navigator.credentials`
 * with the WebAuthn JSON helpers (Chrome 129, Safari 18, Firefox 119 and later). Apple is left out until the Apple
 * Developer account exists: the backend answers 404 for it, so the button could only fail.
 */
internal class BrowserCredentials : PlatformCredentials {
    override val nativeProviders: Set<NativeProvider> = emptySet()

    override val redirectProviders: Set<NativeProvider> = setOf(NativeProvider.Google)

    override val supportsPasskeys: Boolean = hasWebAuthnJson()

    override suspend fun credential(
        provider: NativeProvider,
        nonce: String,
    ): ProviderCredential = throw AuthException(AuthProblem.Unsupported)

    override suspend fun getPasskey(optionsJson: String): String = ceremony { webAuthnGet(optionsJson) }

    override suspend fun createPasskey(optionsJson: String): String = ceremony { webAuthnCreate(optionsJson) }

    override fun redirect(url: String) {
        // Only a provider's own HTTPS page: the repository checked it already, and this is the last line of defense.
        if (url.isProviderSignInUrl()) window.location.assign(url)
    }

    private suspend fun ceremony(start: () -> Promise<CeremonyOutcome>): String {
        if (!supportsPasskeys) throw AuthException(AuthProblem.Unsupported)
        val outcome = start().await<CeremonyOutcome>()
        return outcome.json ?: throw AuthException(ceremonyProblem(outcome.error))
    }
}

/**
 * How a WebAuthn call ended: the credential as JSON, or the name of the error. The promise always resolves to one,
 * since Kotlin/Wasm turns a rejection with a DOMException into a plain Exception that loses the error's name.
 */
private external interface CeremonyOutcome : JsAny {
    val json: String?
    val error: String?
}

private fun ceremonyProblem(name: String?): AuthProblem =
    when (name) {
        // Dismissed, timed out, or no passkey for this site.
        "NotAllowedError", "AbortError" -> AuthProblem.Cancelled
        // A passkey in the exclude list, made by this account on this device or password manager, is already there.
        "InvalidStateError" -> AuthProblem.PasskeyExists
        else -> AuthProblem.PasskeyRejected
    }

private fun hasWebAuthnJson(): Boolean =
    js(
        "typeof PublicKeyCredential !== 'undefined' && typeof PublicKeyCredential.parseRequestOptionsFromJSON === " +
            "'function' && typeof PublicKeyCredential.parseCreationOptionsFromJSON === 'function'",
    )

// Each call settles its promise with a CeremonyOutcome, including errors thrown while parsing the options.
private fun webAuthnGet(options: String): Promise<CeremonyOutcome> =
    js(
        "Promise.resolve().then(function () { return navigator.credentials.get({ publicKey: " +
            "PublicKeyCredential.parseRequestOptionsFromJSON(JSON.parse(options)) }); })" +
            ".then(function (c) { return { json: JSON.stringify(c.toJSON()) }; })" +
            ".catch(function (e) { return { error: e && e.name ? String(e.name) : 'Error' }; })",
    )

private fun webAuthnCreate(options: String): Promise<CeremonyOutcome> =
    js(
        "Promise.resolve().then(function () { return navigator.credentials.create({ publicKey: " +
            "PublicKeyCredential.parseCreationOptionsFromJSON(JSON.parse(options)) }); })" +
            ".then(function (c) { return { json: JSON.stringify(c.toJSON()) }; })" +
            ".catch(function (e) { return { error: e && e.name ? String(e.name) : 'Error' }; })",
    )
