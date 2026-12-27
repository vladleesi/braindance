// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

/**
 * Why an auth request failed, from the backend's error `code` (backend README). Screens map these to their own text;
 * the backend's messages and request details never reach the UI.
 */
sealed interface AuthProblem {
    /** Sign in again: the session ended or the access token was refused after a refresh. */
    data object SessionEnded : AuthProblem

    data object InvalidCredentials : AuthProblem

    data object InvalidCode : AuthProblem

    data object InvalidEmail : AuthProblem

    data object PasskeyRejected : AuthProblem

    /** The device or password manager already holds a passkey for this account, so it made no second one. */
    data object PasskeyExists : AuthProblem

    /** The pending sign-in or code expired; start over. */
    data object Expired : AuthProblem

    data object PasswordTooShort : AuthProblem

    data object PasswordTooLong : AuthProblem

    data object PasswordTooCommon : AuthProblem

    data object PasswordBreached : AuthProblem

    data object EmailInUse : AuthProblem

    data object IdentityInUse : AuthProblem

    /**
     * A Google or Apple sign-in whose address belongs to an account that was made another way. Nothing was created:
     * the person signs in to that account, then connects the provider in Account.
     */
    data object AccountExists : AuthProblem

    data object LastSignInMethod : AuthProblem

    data object EmailRequired : AuthProblem

    /** A sensitive action needs a fresh second factor ([withAuthenticator]) or a recent sign-in. */
    data class StepUpRequired(
        val withAuthenticator: Boolean,
    ) : AuthProblem

    /** Too many tries or requests; [retryAfterSeconds] when the backend said how long. */
    data class TooManyAttempts(
        val locked: Boolean,
        val retryAfterSeconds: Long?,
    ) : AuthProblem

    /** The device or browser check failed (App Check or Turnstile). */
    data object ClientCheckFailed : AuthProblem

    data object Cancelled : AuthProblem

    /**
     * Another page of this browser holds an account, so nothing was sent and this page follows it (the session guard).
     * It is not a failure to show: the page loads again as that account.
     */
    data object AccountChanged : AuthProblem

    /** The platform cannot do this here, such as no passkey provider or no Google account. */
    data object Unsupported : AuthProblem

    data object Network : AuthProblem

    data object Unavailable : AuthProblem

    /** What the request named is gone, such as a device that was already signed out elsewhere. */
    data object NotFound : AuthProblem

    data object Unexpected : AuthProblem

    /**
     * A failure the device's own Google or passkey sheet reported before the backend was asked. Only the apps raise
     * these. [detail] is a fixed code for support, such as "NoCredential", never text from the platform.
     */
    sealed interface OnDevice : AuthProblem {
        val detail: String?
    }

    data class GoogleFailed(
        override val detail: String,
    ) : OnDevice

    /** Android's Google sheet closed with no answer: the person closed it, or Android reports a refusal as a close. */
    data object GoogleClosed : OnDevice {
        override val detail: String? get() = null
    }

    /** The device could not save a passkey. [reason] picks the words, and [detail] says what the platform reported. */
    data class PasskeyNotSaved(
        val reason: Reason,
        override val detail: String,
    ) : OnDevice {
        enum class Reason { ScreenLock, DeviceNotSetUp, NotSupportedHere, Interrupted, Other }
    }

    companion object {
        @Suppress("CyclomaticComplexMethod")
        fun fromCode(
            status: Int,
            code: String?,
            retryAfterSeconds: Long? = null,
        ): AuthProblem =
            when (code) {
                "invalid_credentials" -> InvalidCredentials
                "invalid_code", "invalid_email_code" -> InvalidCode
                "invalid_email" -> InvalidEmail
                "passkey_rejected" -> PasskeyRejected
                "password_too_short" -> PasswordTooShort
                "password_too_long" -> PasswordTooLong
                "password_too_common" -> PasswordTooCommon
                "password_breached" -> PasswordBreached
                "email_in_use", "email_already_set" -> EmailInUse
                "identity_in_use" -> IdentityInUse
                WEB_ACCOUNT_EXISTS -> AccountExists
                "last_sign_in_method" -> LastSignInMethod
                "email_required" -> EmailRequired
                "second_factor_required" -> StepUpRequired(withAuthenticator = true)
                "reauthentication_required" -> StepUpRequired(withAuthenticator = false)
                "mfa_locked", "password_locked" -> TooManyAttempts(locked = true, retryAfterSeconds)
                "mfa_backoff", "password_backoff", "rate_limited" -> TooManyAttempts(locked = false, retryAfterSeconds)
                "app_check_failed", "turnstile_failed" -> ClientCheckFailed
                else -> fromStatus(status, retryAfterSeconds)
            }

        /**
         * Why a browser sign-in came back unfinished, from the backend's `auth_error` redirect: the person turned the
         * provider down, the provider or the account is not available, or the attempt is stale or did not verify.
         */
        fun fromWebSignInError(code: String?): AuthProblem =
            when (code) {
                WEB_ACCESS_DENIED -> Cancelled
                WEB_PROVIDER_UNAVAILABLE, WEB_ACCOUNT_UNAVAILABLE -> Unavailable
                WEB_ACCOUNT_EXISTS -> AccountExists
                else -> Expired
            }

        /**
         * Why connecting a provider in the browser came back unfinished, from the backend's `link_error` redirect: the
         * provider is already on another account, the person turned it down, the provider or the account is not
         * available, or the session ended or the attempt went stale on the way.
         */
        fun fromWebLinkError(code: String?): AuthProblem =
            when (code) {
                "identity_in_use" -> IdentityInUse
                WEB_ACCESS_DENIED -> Cancelled
                WEB_ACCOUNT_UNAVAILABLE, "provider_error" -> Unavailable
                else -> Expired
            }

        private fun fromStatus(
            status: Int,
            retryAfterSeconds: Long?,
        ): AuthProblem =
            when (status) {
                UNAUTHORIZED -> SessionEnded
                NOT_FOUND -> NotFound
                TOO_MANY_REQUESTS -> TooManyAttempts(locked = false, retryAfterSeconds)
                in SERVER_ERRORS -> Unavailable
                else -> Unexpected
            }

        // The `auth_error` values the backend redirects to the web app with (its WebSignInFailed codes).
        private const val WEB_ACCESS_DENIED = "access_denied"
        private const val WEB_PROVIDER_UNAVAILABLE = "provider_unavailable"
        private const val WEB_ACCOUNT_UNAVAILABLE = "account_unavailable"

        // Also the `code` of the API's 409 answer to a native Google or Apple sign-in.
        private const val WEB_ACCOUNT_EXISTS = "account_exists"

        private const val UNAUTHORIZED = 401
        private const val NOT_FOUND = 404
        private const val TOO_MANY_REQUESTS = 429
        private val SERVER_ERRORS = 500..599
    }
}

/** An auth call failed for [problem]. Carries no backend text, so it is safe to log by type. */
class AuthException(
    val problem: AuthProblem,
    cause: Throwable? = null,
) : Exception(problem.toString(), cause)
