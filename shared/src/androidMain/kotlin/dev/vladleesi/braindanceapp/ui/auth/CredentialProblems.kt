// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialCustomException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialInterruptedException
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException
import androidx.credentials.exceptions.CreateCredentialProviderConfigurationException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.CreateCredentialUnsupportedException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.domerrors.AbortError
import androidx.credentials.exceptions.domerrors.ConstraintError
import androidx.credentials.exceptions.domerrors.DataError
import androidx.credentials.exceptions.domerrors.DomError
import androidx.credentials.exceptions.domerrors.EncodingError
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.domerrors.NetworkError
import androidx.credentials.exceptions.domerrors.NotAllowedError
import androidx.credentials.exceptions.domerrors.NotReadableError
import androidx.credentials.exceptions.domerrors.NotSupportedError
import androidx.credentials.exceptions.domerrors.SecurityError
import androidx.credentials.exceptions.domerrors.TimeoutError
import androidx.credentials.exceptions.domerrors.UnknownError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthProblem.PasskeyNotSaved.Reason

// Every detail below is a literal chosen by an `is` check, never a class name read at run time or a message: R8 renames
// the classes in release builds, and a platform message can hold an address or a token.

/** A Google credential that is not a Google ID token. */
internal val googleWrongCredential = AuthProblem.GoogleFailed("WrongCredential")

/** A Google ID token the library could not read. */
internal val googleTokenParsing = AuthProblem.GoogleFailed("TokenParsing")

/** A passkey answer of a type other than a registration. */
internal val passkeyWrongResponse = AuthProblem.PasskeyNotSaved(Reason.Other, "WrongResponse")

/**
 * Why Google's sheet failed. Android reports a refusal for a misconfigured client, such as a signing key without an
 * Android OAuth client, as a cancellation, so a close is [AuthProblem.GoogleClosed] and not silent.
 */
internal fun googleSignInProblem(error: GetCredentialException): AuthProblem =
    when (error) {
        is GetCredentialCancellationException -> AuthProblem.GoogleClosed
        is NoCredentialException -> AuthProblem.GoogleFailed("NoCredential")
        is GetCredentialInterruptedException -> AuthProblem.GoogleFailed("Interrupted")
        is GetCredentialProviderConfigurationException -> AuthProblem.GoogleFailed("ProviderConfiguration")
        is GetCredentialUnsupportedException -> AuthProblem.GoogleFailed("Unsupported")
        is GetCredentialUnknownException -> AuthProblem.GoogleFailed("Unknown")
        is GetCredentialCustomException -> AuthProblem.GoogleFailed("Custom")
        else -> AuthProblem.GoogleFailed("Other")
    }

/** Why a passkey sign-in failed. Kept as it was before the detail codes: only the Google and save paths changed. */
internal fun passkeySignInProblem(error: GetCredentialException): AuthProblem =
    when (error) {
        is GetCredentialCancellationException -> AuthProblem.Cancelled
        is NoCredentialException -> AuthProblem.Unsupported
        else -> AuthProblem.Unexpected
    }

/**
 * Why saving a passkey failed. [screenLockSet] is read after the failure: without a screen lock Android cannot save a
 * passkey, and several different failures follow from that, so the lock is named when nothing more specific is known.
 */
internal fun passkeySaveProblem(
    error: CreateCredentialException,
    screenLockSet: Boolean,
): AuthProblem {
    val notSaved: (Reason, String) -> AuthProblem = { reason, detail -> AuthProblem.PasskeyNotSaved(reason, detail) }
    // A failure with no specific cause: the lock is the likeliest reason when there is none.
    val unknown: (String) -> AuthProblem = { detail ->
        notSaved(if (screenLockSet) Reason.Other else Reason.ScreenLock, detail)
    }
    return when (error) {
        is CreateCredentialCancellationException -> AuthProblem.Cancelled
        // A passkey in the exclude list, this account's, is already on this device.
        is CreatePublicKeyCredentialDomException ->
            if (error.domError is InvalidStateError) AuthProblem.PasskeyExists else unknown(domDetail(error.domError))
        is CreateCredentialProviderConfigurationException -> notSaved(Reason.NotSupportedHere, "ProviderConfiguration")
        is CreateCredentialUnsupportedException -> notSaved(Reason.NotSupportedHere, "Unsupported")
        is CreateCredentialInterruptedException -> notSaved(Reason.Interrupted, "Interrupted")
        is CreateCredentialNoCreateOptionException ->
            notSaved(if (screenLockSet) Reason.DeviceNotSetUp else Reason.ScreenLock, "NoCreateOption")
        is CreateCredentialUnknownException -> unknown("Unknown")
        is CreateCredentialCustomException -> unknown("Custom")
        else -> unknown("Other")
    }
}

@Suppress("CyclomaticComplexMethod")
private fun domDetail(error: DomError): String =
    when (error) {
        is NotAllowedError -> "NotAllowedError"
        is SecurityError -> "SecurityError"
        is ConstraintError -> "ConstraintError"
        is NotSupportedError -> "NotSupportedError"
        is AbortError -> "AbortError"
        is DataError -> "DataError"
        is EncodingError -> "EncodingError"
        is NotReadableError -> "NotReadableError"
        is TimeoutError -> "TimeoutError"
        is UnknownError -> "UnknownError"
        is NetworkError -> "NetworkError"
        else -> "DomOther"
    }
