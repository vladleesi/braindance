// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.ClientAttestation
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import kotlinx.coroutines.suspendCancellableCoroutine
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Implemented in Swift by the iOS app (`NativeAuth.swift`): the Google Sign-In SDK, Sign in with Apple, and passkeys
 * through AuthenticationServices. Completions report an error as `"cancelled"`, `"unsupported"`, or
 * `"failed:<Domain>:<code>"` with an optional `":nolock"` (see `BridgeErrors.kt` for the domains and what they mean).
 * Nothing else about an error leaves Swift. Sign in with Apple receives the backend's nonce as is and sends its SHA-256
 * (lowercase hex) to Apple.
 */
interface IosCredentialBridge {
    val googleAvailable: Boolean
    val appleAvailable: Boolean
    val passkeysAvailable: Boolean

    fun signInWithGoogle(
        nonce: String,
        completion: (idToken: String?, displayName: String?, error: String?) -> Unit,
    )

    fun signInWithApple(
        nonce: String,
        completion: (idToken: String?, displayName: String?, error: String?) -> Unit,
    )

    fun getPasskey(
        optionsJson: String,
        completion: (credentialJson: String?, error: String?) -> Unit,
    )

    fun createPasskey(
        optionsJson: String,
        completion: (credentialJson: String?, error: String?) -> Unit,
    )

    /** A Firebase App Check token (App Attest), or null without Firebase or when attestation failed. */
    fun appCheckToken(
        limitedUse: Boolean,
        completion: (token: String?) -> Unit,
    )
}

/** The bridge the iOS app registered at launch; without one, sign-in offers only email and password. */
object IosCredentials {
    var bridge: IosCredentialBridge? = null
}

internal actual fun platformCredentialsModule(): Module =
    module {
        // The iOS app registers its bridge before Koin starts; App Check tokens come through it.
        IosCredentials.bridge?.let { bridge ->
            single<ClientAttestation> {
                ClientAttestation { limitedUse ->
                    suspendCancellableCoroutine { continuation ->
                        bridge.appCheckToken(limitedUse) { token -> continuation.resume(token) }
                    }
                }
            }
        }
    }

@Composable
internal actual fun rememberPlatformCredentials(): PlatformCredentials =
    remember {
        BridgedCredentials(IosCredentials.bridge)
    }

private class BridgedCredentials(
    private val bridge: IosCredentialBridge?,
) : PlatformCredentials {
    override val nativeProviders: Set<NativeProvider> =
        buildSet {
            if (bridge?.googleAvailable == true) add(NativeProvider.Google)
            if (bridge?.appleAvailable == true) add(NativeProvider.Apple)
        }

    override val redirectProviders: Set<NativeProvider> = emptySet()

    override val supportsPasskeys: Boolean = bridge?.passkeysAvailable == true

    override suspend fun credential(
        provider: NativeProvider,
        nonce: String,
    ): ProviderCredential {
        val bridge = bridge?.takeIf { provider in nativeProviders } ?: throw AuthException(AuthProblem.Unsupported)
        return suspendCancellableCoroutine { continuation ->
            val completion = { idToken: String?, displayName: String?, error: String? ->
                if (idToken != null) {
                    continuation.resume(ProviderCredential(idToken, displayName?.ifBlank { null }))
                } else {
                    continuation.resumeWithException(googleOrAppleFailure(provider, error))
                }
            }
            when (provider) {
                NativeProvider.Google -> bridge.signInWithGoogle(nonce, completion)
                NativeProvider.Apple -> bridge.signInWithApple(nonce, completion)
            }
        }
    }

    override suspend fun getPasskey(optionsJson: String): String =
        passkey(::otherBridgeProblem) { bridge, done -> bridge.getPasskey(optionsJson, done) }

    override suspend fun createPasskey(optionsJson: String): String =
        passkey(::passkeyCreateBridgeProblem) { bridge, done -> bridge.createPasskey(optionsJson, done) }

    override fun redirect(url: String) = Unit

    private suspend fun passkey(
        problemFor: (String?) -> AuthProblem,
        start: (IosCredentialBridge, (String?, String?) -> Unit) -> Unit,
    ): String {
        val bridge = bridge?.takeIf { supportsPasskeys } ?: throw AuthException(AuthProblem.Unsupported)
        return suspendCancellableCoroutine { continuation ->
            start(bridge) { json, error ->
                if (json !=
                    null
                ) {
                    continuation.resume(json)
                } else {
                    continuation.resumeWithException(deviceFailure("Passkey", problemFor(error)))
                }
            }
        }
    }
}

private fun googleOrAppleFailure(
    provider: NativeProvider,
    error: String?,
): AuthException =
    when (provider) {
        NativeProvider.Google -> deviceFailure("Google sign-in", googleBridgeProblem(error))
        NativeProvider.Apple -> AuthException(otherBridgeProblem(error))
    }
