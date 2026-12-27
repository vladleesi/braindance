// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.MAX_EMAIL_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MAX_RECOVERY_CODE_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MAX_SECRET_LENGTH
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod
import dev.vladleesi.braindanceapp.data.auth.isProviderSignInUrl
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.auth.BROWSER_SIGN_IN_RETURN
import dev.vladleesi.braindanceapp.ui.auth.BrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import dev.vladleesi.braindanceapp.ui.auth.SignInNotice
import dev.vladleesi.braindanceapp.ui.auth.SignInStage
import dev.vladleesi.braindanceapp.ui.auth.SignInUiState
import dev.vladleesi.braindanceapp.ui.auth.SignInViewModel
import dev.vladleesi.braindanceapp.utils.asClock
import kotlin.js.JsExport

/** The step of the sign-in flow on screen. Each step names itself in the page title. */
@JsExport
enum class SignInStageKind {
    Options,

    /** Back from a provider, while the cookie becomes a session. */
    Completing,
    EmailSignIn,
    EmailSignUp,

    /** A 6-digit code went to [SignInView.codeSentTo] to confirm a sign-up. */
    ConfirmEmail,
    ForgotPassword,

    /** A code went to [SignInView.codeSentTo] to set a new password. */
    ResetPassword,
    SecondFactor,

    /** The account exists and the username it asked for is being claimed, or could not be: the step asks again. */
    ChooseUsername,

    /** Signed in: the web app goes to [SignInView.nextPath]. */
    Done,
}

@JsExport
enum class SecondFactorKind {
    AuthenticatorApp,
    RecoveryCode,
    Passkey,
}

@JsExport
enum class SignInNoticeKind {
    CodeSent,
    PasswordReset,
}

/** A provider this browser signs in with. Apple stays hidden until it can be offered. */
@JsExport
enum class ProviderKind {
    Google,
}

/**
 * What the sign-in page shows. [problem] belongs to the address field when [emailProblem] is true, else to the step.
 * The second-factor step uses [secondFactorMethod] and offers [otherSecondFactorMethods] to switch to. The only values
 * the person typed that are here are the address and the username, which are public. [usernameProblem] says why the
 * username was refused, and belongs to the username field.
 */
@JsExport
class SignInView internal constructor(
    state: SignInUiState,
    credentials: PlatformCredentials,
    /** Where to go once signed in: the page the person came from, or Home. Never the sign-in page itself. */
    val nextPath: String,
) {
    val stage: SignInStageKind = state.stage.kind()
    val busy: Boolean = state.busy
    val problem: AuthProblemView? = state.problem?.toView()
    val emailProblem: Boolean = state.problem == AuthProblem.InvalidEmail
    val notice: SignInNoticeKind? =
        when (state.notice) {
            SignInNotice.CodeSent -> SignInNoticeKind.CodeSent
            SignInNotice.PasswordReset -> SignInNoticeKind.PasswordReset
            null -> null
        }
    val email: String = state.email
    val username: String = state.username
    val usernameProblem: FormProblemKey? = state.usernameProblem?.let { FormProblemKey.valueOf(it.name) }
    val codeSentTo: String? =
        when (val current = state.stage) {
            is SignInStage.ConfirmEmail -> current.email
            is SignInStage.ResetPassword -> current.email
            else -> null
        }
    val resendSeconds: Int = state.resendSeconds

    /** [resendSeconds] as `m:ss`. */
    val resendClock: String = state.resendSeconds.asClock()
    val secondFactorMethod: SecondFactorKind? = (state.stage as? SignInStage.SecondFactor)?.method?.toKind()
    val otherSecondFactorMethods: Array<SecondFactorKind> =
        (state.stage as? SignInStage.SecondFactor)
            ?.let { stage -> stage.offered(credentials.supportsPasskeys).filter { it != stage.method } }
            ?.map { it.toKind() }
            .orEmpty()
            .toTypedArray()
    val providers: Array<ProviderKind> =
        if (NativeProvider.Google in credentials.redirectProviders) arrayOf(ProviderKind.Google) else emptyArray()
    val passkeysSupported: Boolean = credentials.supportsPasskeys
    val done: Boolean = state.stage is SignInStage.Done
    val newUser: Boolean = (state.stage as? SignInStage.Done)?.newUser == true
}

/**
 * The sign-in flow. One action runs at a time, and a command that arrives while one runs, or with input its step
 * would not accept, is ignored. Passwords and codes pass straight to the call that needs them and are never kept here.
 */
@JsExport
class SignInScreen internal constructor(
    repository: AuthRepository,
    profiles: ProfileRepository,
    browserReturn: BrowserAuthReturn?,
    returnTo: String?,
    private val services: WebServices,
) {
    private val scope = HolderScope()
    private val credentials = services.credentials
    private val viewModel = scope.viewModel("sign-in") { SignInViewModel(repository, profiles, browserReturn) }
    private val nextPath: String = nextPathFor(returnTo)
    private val view = DerivedView(viewModel.state.value, ::toView)

    val state: Observable<SignInView> = view.observable

    init {
        view.follow(viewModel.viewModelScope, viewModel.state)
        val stopListening =
            services.onPageRestored {
                // Back from the provider's page without finishing: the buttons work again and nothing is pending.
                viewModel.pageRestored()
                services.returnPath.clear()
            }
        scope.onDispose(stopListening)
    }

    fun setEmail(email: String) = act { viewModel.onEmailChanged(email.take(MAX_EMAIL_LENGTH)) }

    /** On to the password step with a plausible address. Whether it has an account is never asked. */
    fun continueWithEmail() = act { viewModel.continueWithEmail() }

    fun signIn(enteredPassword: String) =
        act {
            val current = viewModel.state.value
            if (current.stage == SignInStage.EmailSignIn && canSubmit(current, enteredPassword)) {
                viewModel.signInWithPassword(enteredPassword.take(MAX_SECRET_LENGTH))
            }
        }

    /** From the password step: someone new creates an account with the address. */
    fun showCreateAccount() = act { if (stage() == SignInStage.EmailSignIn) show(SignInStage.EmailSignUp) }

    fun showForgotPassword() =
        act { if (viewModel.state.value.stage == SignInStage.EmailSignIn) show(SignInStage.ForgotPassword) }

    /** Back to the first step, such as to change the address. */
    fun showOptions() = act { if (stage().isEmailStep()) show(SignInStage.Options) }

    /** Keeps the username as typed. A text too long for one is never cut here: Kotlin refuses it on Create. */
    fun setUsername(username: String) = act { viewModel.onUsernameChanged(username) }

    /**
     * Sends the code for a new account. False when nothing was sent, such as for a refused username, and the page then
     * keeps the password the person typed.
     */
    fun signUp(newPassword: String): Boolean {
        val current = viewModel.state.value
        return !scope.disposed &&
            current.stage == SignInStage.EmailSignUp &&
            canSubmit(current, newPassword) &&
            viewModel.signUp(newPassword.take(MAX_SECRET_LENGTH))
    }

    /** From the username step: claims the username again. */
    fun saveUsername() = act { viewModel.saveUsername() }

    fun confirmEmail(code: String) =
        act {
            val digits = FieldKind.Code.sanitize(code)
            if (viewModel.state.value.stage is SignInStage.ConfirmEmail && digits.isCompleteCode()) {
                viewModel.confirmEmail(digits)
            }
        }

    /** Sends a new code once the countdown is over. */
    fun resendCode() = act { if (viewModel.state.value.resendSeconds == 0) viewModel.resendCode() }

    fun startPasswordReset() =
        act {
            val current = viewModel.state.value
            if (current.stage == SignInStage.ForgotPassword &&
                current.email.isNotBlank()
            ) {
                viewModel.startPasswordReset()
            }
        }

    fun resetPassword(
        code: String,
        newPassword: String,
    ) = act {
        val digits = FieldKind.Code.sanitize(code)
        if (viewModel.state.value.stage is SignInStage.ResetPassword &&
            digits.isCompleteCode() &&
            newPassword.isNotEmpty()
        ) {
            viewModel.resetPassword(digits, newPassword.take(MAX_SECRET_LENGTH))
        }
    }

    /** Switches to another second factor the step offers. */
    fun chooseSecondFactor(method: SecondFactorKind) =
        act {
            val stage = viewModel.state.value.stage as? SignInStage.SecondFactor ?: return@act
            val chosen = method.toMethod()
            if (chosen in stage.offered(credentials.supportsPasskeys)) viewModel.chooseSecondFactor(chosen)
        }

    /** A code from the authenticator app, or a recovery code, for the method on screen. */
    fun verifySecondFactor(code: String) =
        act {
            val stage = viewModel.state.value.stage as? SignInStage.SecondFactor ?: return@act
            val recovery = stage.method == SecondFactorMethod.RecoveryCode
            val entered = if (recovery) code.trim().take(MAX_RECOVERY_CODE_LENGTH) else FieldKind.Code.sanitize(code)
            if (stage.method != SecondFactorMethod.Passkey && entered.isReadySecondFactor(recovery)) {
                viewModel.verifySecondFactor(entered)
            }
        }

    fun verifySecondFactorWithPasskey() =
        act {
            val stage = viewModel.state.value.stage as? SignInStage.SecondFactor ?: return@act
            if (credentials.supportsPasskeys && SecondFactorMethod.Passkey in stage.methods) {
                viewModel.verifySecondFactorWithPasskey(credentials::getPasskey)
            }
        }

    fun signInWithPasskey() =
        act {
            if (credentials.supportsPasskeys && viewModel.state.value.stage == SignInStage.Options) {
                viewModel.signInWithPasskey(credentials::getPasskey)
            }
        }

    /**
     * Sends the page to Google. The page to come back to is kept for this tab first, so the return lands there once
     * the sign-in is done. Only an allowlisted provider page is ever opened.
     */
    fun signInWithGoogle() =
        act {
            if (viewModel.state.value.stage != SignInStage.Options) return@act
            viewModel.signInInBrowser(NativeProvider.Google, BROWSER_SIGN_IN_RETURN) { url ->
                if (url.isProviderSignInUrl()) {
                    services.returnPath.save(nextPath)
                    credentials.redirect(url)
                }
            }
        }

    /** The step before this one, or false on the first step, where Back leaves the page. */
    fun back(): Boolean = !scope.disposed && viewModel.back()

    fun dispose() = scope.dispose()

    private fun act(block: () -> Unit) {
        if (!scope.disposed) block()
    }

    private fun show(stage: SignInStage) = viewModel.show(stage)

    private fun stage(): SignInStage = viewModel.state.value.stage

    // The password and sign-up steps' button: an address and something typed, and nothing running.
    private fun canSubmit(
        current: SignInUiState,
        typed: String,
    ): Boolean = !current.busy && current.email.isNotBlank() && typed.isNotEmpty()

    private fun toView(state: SignInUiState): SignInView = SignInView(state, credentials, nextPath)

    private companion object {
        val SignInPath = AppPage.SignIn.toWebPath()

        fun nextPathFor(returnTo: String?): String = returnTo?.takeIf { it != SignInPath } ?: AppPage.Home.toWebPath()
    }
}

private fun SignInStage.isEmailStep(): Boolean =
    this == SignInStage.EmailSignIn ||
        this == SignInStage.EmailSignUp ||
        this == SignInStage.ForgotPassword ||
        this is SignInStage.ConfirmEmail ||
        this is SignInStage.ResetPassword

/** The methods this step can switch between: the account's, without the passkey where the browser has none. */
private fun SignInStage.SecondFactor.offered(passkeysSupported: Boolean): List<SecondFactorMethod> =
    methods.filter { it != SecondFactorMethod.Passkey || passkeysSupported }.sortedBy { it.ordinal }

private fun SignInStage.kind(): SignInStageKind =
    when (this) {
        SignInStage.Options -> SignInStageKind.Options
        SignInStage.Completing -> SignInStageKind.Completing
        SignInStage.EmailSignIn -> SignInStageKind.EmailSignIn
        SignInStage.EmailSignUp -> SignInStageKind.EmailSignUp
        is SignInStage.ConfirmEmail -> SignInStageKind.ConfirmEmail
        SignInStage.ForgotPassword -> SignInStageKind.ForgotPassword
        is SignInStage.ResetPassword -> SignInStageKind.ResetPassword
        is SignInStage.SecondFactor -> SignInStageKind.SecondFactor
        SignInStage.ChooseUsername -> SignInStageKind.ChooseUsername
        is SignInStage.Done -> SignInStageKind.Done
    }

internal fun SecondFactorMethod.toKind(): SecondFactorKind =
    when (this) {
        SecondFactorMethod.AuthenticatorApp -> SecondFactorKind.AuthenticatorApp
        SecondFactorMethod.RecoveryCode -> SecondFactorKind.RecoveryCode
        SecondFactorMethod.Passkey -> SecondFactorKind.Passkey
    }

private fun SecondFactorKind.toMethod(): SecondFactorMethod =
    when (this) {
        SecondFactorKind.AuthenticatorApp -> SecondFactorMethod.AuthenticatorApp
        SecondFactorKind.RecoveryCode -> SecondFactorMethod.RecoveryCode
        SecondFactorKind.Passkey -> SecondFactorMethod.Passkey
    }
