// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthResult
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.MAX_EMAIL_LENGTH
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.ProviderCredential
import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod
import dev.vladleesi.braindanceapp.data.auth.SignInStep
import dev.vladleesi.braindanceapp.data.auth.firstToOffer
import dev.vladleesi.braindanceapp.data.auth.isPlausibleEmail
import dev.vladleesi.braindanceapp.logger.BLogger
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** The step of the sign-in flow on screen. */
sealed interface SignInStage {
    data object Options : SignInStage

    /** Browsers back from a provider while the cookie becomes a session. */
    data object Completing : SignInStage

    data object EmailSignIn : SignInStage

    data object EmailSignUp : SignInStage

    /** The address got a 6-digit code to confirm a sign-up. */
    data class ConfirmEmail(
        val email: String,
        val password: String,
        val displayName: String?,
    ) : SignInStage

    data object ForgotPassword : SignInStage

    data class ResetPassword(
        val email: String,
    ) : SignInStage

    data class SecondFactor(
        val mfaToken: String?,
        val methods: Set<SecondFactorMethod>,
        val method: SecondFactorMethod,
    ) : SignInStage

    data class Done(
        val newUser: Boolean,
    ) : SignInStage
}

/** A short confirmation shown on the current step, such as "Password changed. Sign in with it." */
enum class SignInNotice {
    CodeSent,
    PasswordReset,
}

data class SignInUiState(
    val stage: SignInStage = SignInStage.Options,
    val busy: Boolean = false,
    val problem: AuthProblem? = null,
    val notice: SignInNotice? = null,
    /** The address typed on any email step, kept when moving between them. */
    val email: String = "",
    /** Seconds until a new confirmation code may be asked for; 0 when it may be now. */
    val resendSeconds: Int = 0,
)

/**
 * The sign-in flow. One action runs at a time: a second tap while one is busy is ignored, so a code or nonce is never
 * spent twice. Platform pieces (Credential Manager, Sign in with Apple, passkeys) come in as lambdas from the screen,
 * since they need the current activity or window.
 *
 * It offers nothing while a session exists: the browser holds one account, and the apps one per install (D24). While
 * the session is not known yet it is busy and takes no command, and it asks the store itself, treating a store it
 * cannot read as signed out. Once the session is signed in, and no action of its own is running, it moves to
 * [SignInStage.Done] and the screen leaves for the next page. An action of its own keeps its result.
 */
@Suppress("TooManyFunctions")
class SignInViewModel(
    private val repository: AuthRepository,
    /** How a browser came back from a provider, if it did: this screen finishes that sign-in. */
    browserReturn: BrowserAuthReturn? = null,
) : ViewModel() {
    private val mutableState =
        MutableStateFlow(
            SignInUiState(
                stage =
                    when (browserReturn) {
                        BrowserAuthReturn.Completed -> SignInStage.Completing
                        // The redirect's list only says which buttons to show. The backend still decides what works.
                        is BrowserAuthReturn.SecondFactor ->
                            SignInStage.SecondFactor(
                                mfaToken = null,
                                methods = browserReturn.methods,
                                method = browserReturn.methods.firstToOffer(),
                            )
                        is BrowserAuthReturn.Failed, is BrowserAuthReturn.AccountReturn, null -> SignInStage.Options
                    },
                // Turning the provider down is the person's choice, not an error to report.
                problem = (browserReturn as? BrowserAuthReturn.Failed)?.problem?.takeIf { it != AuthProblem.Cancelled },
            ),
        )
    val state: StateFlow<SignInUiState> = mutableState.asStateFlow()
    private var job: Job? = null
    private var cooldown: Job? = null

    /** Whether an action of this screen's own is running: its result, not the session's state, ends the step. */
    private var ownAction = false

    /** Whether the session is not known yet, so the screen is busy and takes no command. */
    private var waiting = false

    init {
        if (browserReturn == BrowserAuthReturn.Completed) completeBrowserSignIn()
        if (repository.state.value == AuthState.Unknown) {
            waiting = true
            mutableState.update { it.copy(busy = true) }
        }
        viewModelScope.launch {
            repository.state.collect { follow(it) }
        }
        if (waiting) {
            viewModelScope.launch {
                // A store that cannot be read (a locked Keychain) leaves the state unknown: sign-in is offered
                // as before.
                try {
                    repository.restore()
                } catch (
                    @Suppress("SwallowedException") error: AuthException,
                ) {
                    BLogger.warning(message = "The stored session could not be read: ${error.problem}")
                }
                stopWaiting()
            }
        }
    }

    private fun follow(account: AuthState) {
        when (account) {
            AuthState.Unknown -> Unit
            AuthState.SignedOut -> stopWaiting()
            is AuthState.SignedIn -> {
                waiting = false
                if (ownAction) return
                mutableState.update {
                    if (it.stage is SignInStage.Done) {
                        it
                    } else {
                        it.copy(
                            stage = SignInStage.Done(false),
                            busy = false,
                            problem = null,
                            notice = null,
                        )
                    }
                }
            }
        }
    }

    private fun stopWaiting() {
        if (!waiting) return
        waiting = false
        if (!ownAction) mutableState.update { it.copy(busy = false) }
    }

    fun show(stage: SignInStage) {
        if (state.value.busy) return
        mutableState.update { it.copy(stage = stage, problem = null, notice = null) }
    }

    fun onEmailChanged(email: String) {
        mutableState.update { it.copy(email = email.take(MAX_EMAIL_LENGTH), problem = null) }
    }

    /**
     * The first step: with a plausible address, on to the password. Whether the address has an account is never
     * asked, so this step cannot be used to find out who has one; someone new chooses "Create an account" from the
     * password step.
     */
    fun continueWithEmail() {
        if (state.value.busy) return
        if (!isPlausibleEmail(state.value.email)) {
            mutableState.update { it.copy(problem = AuthProblem.InvalidEmail, notice = null) }
            return
        }
        mutableState.update {
            it.copy(
                email = it.email.trim(),
                stage = SignInStage.EmailSignIn,
                problem = null,
                notice = null,
            )
        }
    }

    fun back(): Boolean {
        val stage = state.value.stage
        val previous =
            when (stage) {
                SignInStage.Options, SignInStage.Completing, is SignInStage.Done -> return false
                is SignInStage.ConfirmEmail -> SignInStage.EmailSignUp
                SignInStage.ForgotPassword, is SignInStage.ResetPassword -> SignInStage.EmailSignIn
                else -> SignInStage.Options
            }
        job?.cancel()
        cooldown?.cancel()
        mutableState.update {
            it.copy(
                stage = previous,
                busy = false,
                problem = null,
                notice = null,
                resendSeconds = 0,
            )
        }
        return true
    }

    fun signInWith(
        provider: NativeProvider,
        credential: suspend (nonce: String) -> ProviderCredential,
    ) = run { repository.signInWith(provider, credential).toStage() }

    /** Browsers: sends the page to the provider, which returns to [returnTo] on the web app. */
    fun signInInBrowser(
        provider: NativeProvider,
        returnTo: String,
        redirect: (String) -> Unit,
    ) = run {
        when (val url = repository.webSignInUrl(provider, returnTo)) {
            is AuthResult.Success -> {
                redirect(url.value)
                // The page is leaving; stay busy so nothing else starts.
                Outcome.Stay(busy = true)
            }
            is AuthResult.Failure -> Outcome.Problem(url.problem)
        }
    }

    /** The browser showed this page again from its cache after Back from the provider's page, so it takes actions. */
    fun pageRestored() {
        mutableState.update { if (it.busy && it.stage is SignInStage.Options) it.copy(busy = false) else it }
    }

    fun signInWithPasskey(assert: suspend (String) -> String) = run { repository.passkeySignIn(assert).toStage() }

    fun signInWithPassword(password: String) = run { repository.passwordSignIn(state.value.email, password).toStage() }

    fun signUp(
        password: String,
        displayName: String?,
    ) = run {
        val email = state.value.email
        when (val sent = repository.emailSignUp(email, password, displayName)) {
            is AuthResult.Success ->
                Outcome.Next(
                    SignInStage.ConfirmEmail(email, password, displayName),
                    SignInNotice.CodeSent,
                )
            is AuthResult.Failure -> Outcome.Problem(sent.problem)
        }
    }

    fun confirmEmail(code: String) =
        run {
            val stage = state.value.stage as? SignInStage.ConfirmEmail ?: return@run Outcome.Stay()
            repository.emailVerify(stage.email, code).toStage()
        }

    /** Sends a new code by starting the sign-up again; the backend limits how often. */
    fun resendCode() =
        run {
            if (state.value.resendSeconds > 0) return@run Outcome.Stay()
            val stage = state.value.stage as? SignInStage.ConfirmEmail ?: return@run Outcome.Stay()
            when (val sent = repository.emailSignUp(stage.email, stage.password, stage.displayName)) {
                is AuthResult.Success -> Outcome.Next(stage, SignInNotice.CodeSent)
                is AuthResult.Failure -> Outcome.Problem(sent.problem)
            }
        }

    fun startPasswordReset() =
        run {
            val email = state.value.email
            when (val sent = repository.passwordResetStart(email)) {
                is AuthResult.Success -> Outcome.Next(SignInStage.ResetPassword(email), SignInNotice.CodeSent)
                is AuthResult.Failure -> Outcome.Problem(sent.problem)
            }
        }

    fun resetPassword(
        code: String,
        password: String,
    ) = run {
        val stage = state.value.stage as? SignInStage.ResetPassword ?: return@run Outcome.Stay()
        when (val reset = repository.passwordReset(stage.email, code, password)) {
            // Every session ended; sign in with the new password.
            is AuthResult.Success -> Outcome.Next(SignInStage.EmailSignIn, SignInNotice.PasswordReset)
            is AuthResult.Failure -> Outcome.Problem(reset.problem)
        }
    }

    fun chooseSecondFactor(method: SecondFactorMethod) {
        val stage = state.value.stage as? SignInStage.SecondFactor ?: return
        show(stage.copy(method = method))
    }

    fun verifySecondFactor(code: String) =
        run {
            val stage = state.value.stage as? SignInStage.SecondFactor ?: return@run Outcome.Stay()
            val result =
                if (stage.method == SecondFactorMethod.RecoveryCode) {
                    repository.verifyRecoveryCode(stage.mfaToken, code)
                } else {
                    repository.verifyAuthenticatorCode(stage.mfaToken, code)
                }
            result.toStage()
        }

    fun verifySecondFactorWithPasskey(assert: suspend (String) -> String) =
        run {
            val stage = state.value.stage as? SignInStage.SecondFactor ?: return@run Outcome.Stay()
            repository.verifyPasskey(stage.mfaToken, assert).toStage()
        }

    /** Browsers back from a provider: turns the refresh cookie into a session. */
    private fun completeBrowserSignIn() =
        run {
            when (val done = repository.completeBrowserSignIn()) {
                is AuthResult.Success ->
                    if (done.value) {
                        Outcome.Next(
                            SignInStage.Done(newUser = false),
                        )
                    } else {
                        Outcome.Failed(AuthProblem.Expired)
                    }
                is AuthResult.Failure -> Outcome.Failed(done.problem)
            }
        }

    private fun run(action: suspend () -> Outcome) {
        if (state.value.busy) return
        ownAction = true
        mutableState.update { it.copy(busy = true, problem = null, notice = null) }
        job =
            viewModelScope.launch {
                val outcome =
                    try {
                        action()
                    } finally {
                        ownAction = false
                    }
                mutableState.update { current ->
                    when (outcome) {
                        is Outcome.Next -> current.copy(stage = outcome.stage, busy = false, notice = outcome.notice)
                        is Outcome.Problem ->
                            current.copy(
                                busy = false,
                                problem = outcome.problem.inContext(current.stage),
                            )
                        is Outcome.Failed ->
                            current.copy(
                                stage = SignInStage.Options,
                                busy = false,
                                problem = outcome.problem,
                            )
                        is Outcome.Stay -> current.copy(busy = outcome.busy)
                    }
                }
                if (outcome is Outcome.Next && outcome.stage is SignInStage.ConfirmEmail) startResendCooldown()
            }
    }

    /** A new code can be asked for after [RESEND_COOLDOWN_SECONDS]; the backend limits how many in any case. */
    private fun startResendCooldown() {
        cooldown?.cancel()
        mutableState.update { it.copy(resendSeconds = RESEND_COOLDOWN_SECONDS) }
        cooldown =
            viewModelScope.launch {
                while (state.value.resendSeconds > 0) {
                    delay(1.seconds)
                    mutableState.update { it.copy(resendSeconds = (it.resendSeconds - 1).coerceAtLeast(0)) }
                }
            }
    }

    private fun AuthResult<SignInStep>.toStage(): Outcome =
        when (this) {
            is AuthResult.Failure -> Outcome.Problem(problem)
            is AuthResult.Success ->
                when (val step = value) {
                    is SignInStep.Done -> Outcome.Next(SignInStage.Done(step.newUser))
                    is SignInStep.SecondFactor ->
                        Outcome.Next(
                            SignInStage.SecondFactor(
                                mfaToken = step.mfaToken,
                                methods = step.methods,
                                method = step.methods.firstToOffer(),
                            ),
                        )
                }
        }

    /** A 401 on the second step means the 5-minute pending sign-in ran out, not that a session ended. */
    private fun AuthProblem.inContext(stage: SignInStage): AuthProblem? =
        when {
            // Turning the provider down, or finding that another tab of this browser signed in (the page follows it),
            // is not a problem to report.
            this == AuthProblem.Cancelled || this == AuthProblem.AccountChanged -> null
            this == AuthProblem.SessionEnded && stage is SignInStage.SecondFactor -> AuthProblem.Expired
            else -> this
        }

    private sealed interface Outcome {
        data class Next(
            val stage: SignInStage,
            val notice: SignInNotice? = null,
        ) : Outcome

        data class Problem(
            val problem: AuthProblem,
        ) : Outcome

        /** The step itself failed; back to the options with [problem] shown. */
        data class Failed(
            val problem: AuthProblem,
        ) : Outcome

        data class Stay(
            val busy: Boolean = false,
        ) : Outcome
    }
}

private const val RESEND_COOLDOWN_SECONDS = 60
