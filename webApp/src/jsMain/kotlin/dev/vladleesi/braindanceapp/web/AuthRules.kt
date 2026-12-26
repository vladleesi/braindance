// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.CODE_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MAX_EMAIL_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MAX_NAME_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MAX_RECOVERY_CODE_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MAX_SECRET_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MIN_PASSWORD_LENGTH
import kotlin.js.JsExport

/** Why a sign-in or account call failed. The web app words each one; the backend's own text never reaches it. */
@JsExport
enum class AuthProblemCode {
    SessionEnded,
    InvalidCredentials,
    InvalidCode,
    InvalidEmail,
    PasskeyRejected,
    PasskeyExists,
    Expired,
    PasswordTooShort,
    PasswordTooLong,
    PasswordTooCommon,
    PasswordBreached,
    EmailInUse,
    IdentityInUse,
    AccountExists,
    LastSignInMethod,
    EmailRequired,
    StepUpRequired,
    TooManyAttempts,
    ClientCheckFailed,
    Cancelled,
    Unsupported,
    Network,
    Unavailable,
    NotFound,
    Unexpected,
}

/**
 * A problem to show. [locked] and [retryAfterSeconds] belong to too many attempts, [withAuthenticator] to a step-up
 * that asks for the authenticator app rather than a recent sign-in.
 */
@JsExport
class AuthProblemView internal constructor(
    val code: AuthProblemCode,
    val locked: Boolean,
    val retryAfterSeconds: Int?,
    val withAuthenticator: Boolean,
)

internal fun AuthProblem.toView(): AuthProblemView =
    when (this) {
        is AuthProblem.StepUpRequired -> AuthProblemView(AuthProblemCode.StepUpRequired, false, null, withAuthenticator)
        is AuthProblem.TooManyAttempts ->
            AuthProblemView(
                code = AuthProblemCode.TooManyAttempts,
                locked = locked,
                retryAfterSeconds = retryAfterSeconds?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt(),
                withAuthenticator = false,
            )
        else -> AuthProblemView(code(), false, null, false)
    }

@Suppress("CyclomaticComplexMethod")
private fun AuthProblem.code(): AuthProblemCode =
    when (this) {
        AuthProblem.SessionEnded -> AuthProblemCode.SessionEnded
        AuthProblem.InvalidCredentials -> AuthProblemCode.InvalidCredentials
        AuthProblem.InvalidCode -> AuthProblemCode.InvalidCode
        AuthProblem.InvalidEmail -> AuthProblemCode.InvalidEmail
        AuthProblem.PasskeyRejected -> AuthProblemCode.PasskeyRejected
        AuthProblem.PasskeyExists -> AuthProblemCode.PasskeyExists
        AuthProblem.Expired -> AuthProblemCode.Expired
        AuthProblem.PasswordTooShort -> AuthProblemCode.PasswordTooShort
        AuthProblem.PasswordTooLong -> AuthProblemCode.PasswordTooLong
        AuthProblem.PasswordTooCommon -> AuthProblemCode.PasswordTooCommon
        AuthProblem.PasswordBreached -> AuthProblemCode.PasswordBreached
        AuthProblem.EmailInUse -> AuthProblemCode.EmailInUse
        AuthProblem.IdentityInUse -> AuthProblemCode.IdentityInUse
        AuthProblem.AccountExists -> AuthProblemCode.AccountExists
        AuthProblem.LastSignInMethod -> AuthProblemCode.LastSignInMethod
        AuthProblem.EmailRequired -> AuthProblemCode.EmailRequired
        is AuthProblem.StepUpRequired -> AuthProblemCode.StepUpRequired
        is AuthProblem.TooManyAttempts -> AuthProblemCode.TooManyAttempts
        AuthProblem.ClientCheckFailed -> AuthProblemCode.ClientCheckFailed
        // Another tab holds an account: the page follows it, so this screen shows nothing, as when a person cancels.
        AuthProblem.Cancelled, AuthProblem.AccountChanged -> AuthProblemCode.Cancelled
        AuthProblem.Unsupported -> AuthProblemCode.Unsupported
        AuthProblem.Network -> AuthProblemCode.Network
        AuthProblem.Unavailable -> AuthProblemCode.Unavailable
        AuthProblem.NotFound -> AuthProblemCode.NotFound
        AuthProblem.Unexpected -> AuthProblemCode.Unexpected
        // Only the apps raise these, from their own Google and passkey sheets, so the web never shows them.
        is AuthProblem.OnDevice -> AuthProblemCode.Unexpected
    }

/** A sign-in or account field, by the limit and input rule it follows. */
@JsExport
enum class FieldKind {
    Email,
    Password,
    NewPassword,

    /** An email or authenticator code: digits only. */
    Code,
    RecoveryCode,
    Name,
}

/**
 * The limits of every sign-in and account field and when each step's main action may run, the same rules the Android
 * and iOS screens apply. Fields take [maxLength], text goes through [sanitize] as it is typed, and a button is enabled
 * when its predicate says so. The facade's commands check the same rules again and ignore input that breaks them.
 */
@JsExport
class AuthRules internal constructor() {
    val codeLength: Int = CODE_LENGTH
    val minPasswordLength: Int = MIN_PASSWORD_LENGTH
    val maxEmail: Int = MAX_EMAIL_LENGTH
    val maxSecret: Int = MAX_SECRET_LENGTH
    val maxRecoveryCode: Int = MAX_RECOVERY_CODE_LENGTH
    val maxName: Int = MAX_NAME_LENGTH

    fun maxLength(field: FieldKind): Int = field.maxLength()

    /** [text] as the field keeps it: cut to the field's length, and for codes, only its ASCII digits. */
    fun sanitize(
        field: FieldKind,
        text: String,
    ): String = field.sanitize(text)

    /** Whether a new password is long enough for the requirement shown under it. The backend decides. */
    fun meetsPasswordLength(text: String): Boolean = text.length >= MIN_PASSWORD_LENGTH

    /** Whether [code] is a whole email or authenticator code: exactly [codeLength] ASCII digits. */
    fun isCompleteCode(code: String): Boolean = code.isCompleteCode()

    /** The first step's Continue. The address itself is checked when it is pressed. */
    fun canContinueWithEmail(busy: Boolean): Boolean = !busy

    fun canSignIn(
        email: String,
        enteredPassword: String,
        busy: Boolean,
    ): Boolean = signInReady(email, enteredPassword, busy)

    fun canSignUp(
        email: String,
        newPassword: String,
        busy: Boolean,
    ): Boolean = signInReady(email, newPassword, busy)

    fun canConfirmCode(
        code: String,
        busy: Boolean,
    ): Boolean = !busy && code.isCompleteCode()

    fun canResendCode(
        resendSeconds: Int,
        busy: Boolean,
    ): Boolean = !busy && resendSeconds == 0

    fun canSendResetCode(
        email: String,
        busy: Boolean,
    ): Boolean = !busy && email.isNotBlank()

    fun canResetPassword(
        code: String,
        newPassword: String,
        busy: Boolean,
    ): Boolean = !busy && code.isCompleteCode() && newPassword.isNotEmpty()

    /** A second factor or step-up code: a whole code from the app, or any recovery code. */
    fun canVerifyCode(
        code: String,
        recovery: Boolean,
        busy: Boolean,
    ): Boolean = !busy && code.isReadySecondFactor(recovery)

    fun canSavePassword(
        newPassword: String,
        busy: Boolean,
    ): Boolean = !busy && newPassword.isNotEmpty()

    fun canSendEmailCode(
        email: String,
        busy: Boolean,
    ): Boolean = !busy && email.isNotBlank()

    /** Delete stays off until the person ticks that they understand. */
    fun canDeleteAccount(
        understood: Boolean,
        busy: Boolean,
    ): Boolean = !busy && understood
}

internal fun FieldKind.maxLength(): Int =
    when (this) {
        FieldKind.Email -> MAX_EMAIL_LENGTH
        FieldKind.Password, FieldKind.NewPassword -> MAX_SECRET_LENGTH
        FieldKind.Code -> CODE_LENGTH
        FieldKind.RecoveryCode -> MAX_RECOVERY_CODE_LENGTH
        FieldKind.Name -> MAX_NAME_LENGTH
    }

// Codes are ASCII digits. Digits of other scripts pass Char.isDigit, and the backend would refuse them.
private fun Char.isCodeDigit(): Boolean = this in '0'..'9'

internal fun FieldKind.sanitize(text: String): String =
    (if (this == FieldKind.Code) text.filter { it.isCodeDigit() } else text).take(maxLength())

internal fun String.isCompleteCode(): Boolean = length == CODE_LENGTH && all { it.isCodeDigit() }

internal fun String.isReadySecondFactor(recovery: Boolean): Boolean =
    if (recovery) isNotBlank() && length <= MAX_RECOVERY_CODE_LENGTH else isCompleteCode()

private fun signInReady(
    email: String,
    secret: String,
    busy: Boolean,
): Boolean = !busy && email.isNotBlank() && secret.isNotEmpty()
