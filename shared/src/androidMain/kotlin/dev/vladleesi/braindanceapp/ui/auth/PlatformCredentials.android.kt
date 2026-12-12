// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import android.app.Activity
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
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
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
        val credential = get(GetCredentialRequest.Builder().addCredentialOption(option).build())
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            throw AuthException(AuthProblem.Unexpected)
        }
        return try {
            val google = GoogleIdTokenCredential.createFrom(credential.data)
            ProviderCredential(idToken = google.idToken, displayName = google.displayName)
        } catch (error: GoogleIdTokenParsingException) {
            throw AuthException(AuthProblem.Unexpected, error)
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
            } catch (error: CreateCredentialCancellationException) {
                throw AuthException(AuthProblem.Cancelled, error)
            } catch (error: CreatePublicKeyCredentialDomException) {
                // InvalidStateError: a passkey in the exclude list, this account's, is already on this device.
                val exists = error.domError is InvalidStateError
                throw AuthException(if (exists) AuthProblem.PasskeyExists else AuthProblem.PasskeyRejected, error)
            } catch (error: CreateCredentialException) {
                throw AuthException(AuthProblem.PasskeyRejected, error)
            }
        return (response as? CreatePublicKeyCredentialResponse)?.registrationResponseJson
            ?: throw AuthException(AuthProblem.PasskeyRejected)
    }

    override fun redirect(url: String) = Unit

    private suspend fun get(request: GetCredentialRequest) =
        try {
            checkNotNull(manager).getCredential(checkNotNull(activity), request).credential
        } catch (error: GetCredentialCancellationException) {
            throw AuthException(AuthProblem.Cancelled, error)
        } catch (error: NoCredentialException) {
            throw AuthException(AuthProblem.Unsupported, error)
        } catch (error: GetCredentialException) {
            throw AuthException(AuthProblem.Unexpected, error)
        }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
