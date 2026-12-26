// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import dev.vladleesi.braindanceapp.data.config.LocalAppEndpoints
import org.koin.core.module.Module
import org.koin.dsl.module

/** The names of the flows in a debug log line, as `deviceFailure` writes them. */
private const val GOOGLE_FLOW = "Google sign-in"
private const val PASSKEY_FLOW = "Passkey"

/** The Android app registers its App Check provider itself (see `initKoin`), so the bridge adds nothing. */
internal actual fun platformCredentialsModule(): Module = module { }

@Composable
internal actual fun rememberPlatformCredentials(): PlatformCredentials {
    val context = LocalContext.current
    val googleClientId = LocalAppEndpoints.current.googleWebClientId
    return remember(context, googleClientId) { AndroidCredentials(context.findActivity(), googleClientId) }
}

/**
 * Credential Manager: Sign in with Google (an ID token for the backend's nonce, audience the web client ID) and
 * passkeys (API 28 and later). Sign in with Apple has no Android SDK; it needs the backend's app handoff.
 */
private class AndroidCredentials(
    private val activity: Activity?,
    /** This environment's Google web client: the audience the backend accepts. */
    private val googleClientId: String,
) : PlatformCredentials {
    private val manager = activity?.let(CredentialManager::create)

    override val nativeProviders: Set<NativeProvider> =
        if (manager != null &&
            googleClientId.isNotEmpty()
        ) {
            setOf(NativeProvider.Google)
        } else {
            emptySet()
        }

    override val redirectProviders: Set<NativeProvider> = emptySet()

    override val supportsPasskeys: Boolean = manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    override suspend fun credential(
        provider: NativeProvider,
        nonce: String,
    ): ProviderCredential {
        if (provider != NativeProvider.Google ||
            provider !in nativeProviders
        ) {
            throw AuthException(AuthProblem.Unsupported)
        }
        val option =
            GetSignInWithGoogleOption
                .Builder(serverClientId = googleClientId)
                .setNonce(nonce)
                .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential =
            try {
                checkNotNull(manager).getCredential(checkNotNull(activity), request).credential
            } catch (error: GetCredentialException) {
                throw deviceFailure(GOOGLE_FLOW, googleSignInProblem(error), error)
            }
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            throw deviceFailure(GOOGLE_FLOW, googleWrongCredential)
        }
        return try {
            val google = GoogleIdTokenCredential.createFrom(credential.data)
            ProviderCredential(idToken = google.idToken, displayName = google.displayName)
        } catch (error: GoogleIdTokenParsingException) {
            throw deviceFailure(GOOGLE_FLOW, googleTokenParsing, error)
        }
    }

    override suspend fun getPasskey(optionsJson: String): String {
        if (!supportsPasskeys) throw AuthException(AuthProblem.Unsupported)
        val request =
            GetCredentialRequest
                .Builder()
                .addCredentialOption(
                    GetPublicKeyCredentialOption(optionsJson),
                ).build()
        val credential = get(request) as? PublicKeyCredential ?: throw AuthException(AuthProblem.PasskeyRejected)
        return credential.authenticationResponseJson
    }

    override suspend fun createPasskey(optionsJson: String): String {
        val manager = manager?.takeIf { supportsPasskeys } ?: throw AuthException(AuthProblem.Unsupported)
        val activity = checkNotNull(activity)
        val response =
            try {
                manager.createCredential(activity, CreatePublicKeyCredentialRequest(optionsJson))
            } catch (error: CreateCredentialException) {
                throw deviceFailure(
                    PASSKEY_FLOW,
                    passkeySaveProblem(error, screenLockSet = activity.hasScreenLock()),
                    error,
                )
            }
        return (response as? CreatePublicKeyCredentialResponse)?.registrationResponseJson
            ?: throw deviceFailure(PASSKEY_FLOW, passkeyWrongResponse)
    }

    override fun redirect(url: String) = Unit

    private suspend fun get(request: GetCredentialRequest) =
        try {
            checkNotNull(manager).getCredential(checkNotNull(activity), request).credential
        } catch (error: GetCredentialException) {
            throw AuthException(passkeySignInProblem(error), error)
        }
}

/** Read after a failure to name a missing lock. A device that cannot say counts as locked, so no lock is blamed. */
private fun Activity.hasScreenLock(): Boolean = getSystemService(KeyguardManager::class.java)?.isDeviceSecure ?: true

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
