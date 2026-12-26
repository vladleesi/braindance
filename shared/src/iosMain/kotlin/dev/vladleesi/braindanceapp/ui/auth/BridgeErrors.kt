// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthProblem.PasskeyNotSaved.Reason

// The Swift bridge reports an error as "cancelled", "unsupported", or "failed:<Domain>:<code>" with an optional
// ":nolock". It never sends an error's description or user info, which can hold personal data, and anything this
// parser does not recognize becomes the detail "Other".

private const val CANCELLED = "cancelled"
private const val UNSUPPORTED = "unsupported"
private const val UNRECOGNIZED = "Other"
private const val AUTHORIZATION_DOMAIN = "ASAuthorization"
private const val NETWORK_DOMAIN = "NSURL"
private const val OPTIONS_DOMAIN = "Options"
private const val RESPONSE_DOMAIN = "Response"

/** AuthenticationServices code 1006: a passkey in the exclude list already exists on this device. */
private const val MATCHED_EXCLUDED_CREDENTIAL = 1006

/**
 * AuthenticationServices code 1010, from iOS 26: no passcode or no password manager for passkeys. Its enum case needs
 * iOS 26 and the app supports iOS 15, so the number is compared.
 */
private const val DEVICE_NOT_CONFIGURED = 1010

private val failure = Regex("^failed:(ASAuthorization|GIDSignIn|NSURL|Other|Options|Response):(-?\\d{1,6})(:nolock)?$")

/** One `failed:` report: the error [domain], its [code], and whether the device has no passcode ([noLock]). */
private class BridgeFailure(
    val domain: String,
    val code: Int,
    val noLock: Boolean,
) {
    /** A fixed text for support. The code of a domain that carries none, such as [OPTIONS_DOMAIN], is left out. */
    val detail: String get() = if (domain == OPTIONS_DOMAIN || domain == RESPONSE_DOMAIN) domain else "$domain $code"
}

private fun parseFailure(error: String?): BridgeFailure? {
    val match = error?.let(failure::matchEntire) ?: return null
    val (domain, code, noLock) = match.destructured
    return BridgeFailure(domain, code.toInt(), noLock.isNotEmpty())
}

/** Why Google's sheet failed on iOS. A close is the person's, because Google shows its own error page in the sheet. */
internal fun googleBridgeProblem(error: String?): AuthProblem {
    if (error == CANCELLED) return AuthProblem.Cancelled
    if (error == UNSUPPORTED) return AuthProblem.Unsupported
    val parsed = parseFailure(error)
    return when {
        parsed?.domain == NETWORK_DOMAIN -> AuthProblem.Network
        parsed != null -> AuthProblem.GoogleFailed(parsed.detail)
        else -> AuthProblem.GoogleFailed(UNRECOGNIZED)
    }
}

/** Why saving a passkey failed on iOS. */
internal fun passkeyCreateBridgeProblem(error: String?): AuthProblem {
    if (error == CANCELLED) return AuthProblem.Cancelled
    if (error == UNSUPPORTED) return AuthProblem.Unsupported
    val parsed = parseFailure(error) ?: return AuthProblem.PasskeyNotSaved(Reason.Other, UNRECOGNIZED)
    val domain = parsed.domain
    val fromAuthorization = domain == AUTHORIZATION_DOMAIN
    if (fromAuthorization && parsed.code == MATCHED_EXCLUDED_CREDENTIAL) return AuthProblem.PasskeyExists
    val reason =
        when {
            domain == OPTIONS_DOMAIN || domain == RESPONSE_DOMAIN -> Reason.Other
            parsed.noLock -> Reason.ScreenLock
            fromAuthorization && parsed.code == DEVICE_NOT_CONFIGURED -> Reason.DeviceNotSetUp
            else -> Reason.Other
        }
    return AuthProblem.PasskeyNotSaved(reason, parsed.detail)
}

/** Why Sign in with Apple or a passkey sign-in failed. Unchanged: only Google and saving a passkey name more. */
internal fun otherBridgeProblem(error: String?): AuthProblem =
    when (error) {
        CANCELLED -> AuthProblem.Cancelled
        UNSUPPORTED -> AuthProblem.Unsupported
        else -> AuthProblem.Unexpected
    }
