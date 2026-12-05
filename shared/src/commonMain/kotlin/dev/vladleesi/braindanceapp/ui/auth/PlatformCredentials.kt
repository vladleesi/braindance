// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.runtime.Composable
import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential

/**
 * The platform's sign-in pieces: Credential Manager on Android, AuthenticationServices and the Google Sign-In SDK on
 * iOS, the browser on the web. Each call throws [AuthException] with `Cancelled` when the person dismissed the system
 * sheet, and `Unsupported` when this device cannot do it.
 */
interface PlatformCredentials {
    /** Providers that return an ID token on this device. */
    val nativeProviders: Set<NativeProvider>

    /** Providers this device signs in with by sending the page to the provider (the web app). */
    val redirectProviders: Set<NativeProvider>

    val supportsPasskeys: Boolean

    suspend fun credential(
        provider: NativeProvider,
        nonce: String,
    ): ProviderCredential

    /** Runs a WebAuthn assertion for the options JSON and returns the credential as WebAuthn JSON. */
    suspend fun getPasskey(optionsJson: String): String

    /** Runs a WebAuthn registration for the options JSON and returns the credential as WebAuthn JSON. */
    suspend fun createPasskey(optionsJson: String): String

    /** Sends this page to [url] (browser sign-in). Apps never call it. */
    fun redirect(url: String)
}

@Composable
internal expect fun rememberPlatformCredentials(): PlatformCredentials
