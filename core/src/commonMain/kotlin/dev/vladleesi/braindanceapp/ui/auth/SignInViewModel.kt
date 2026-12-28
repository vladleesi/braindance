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
import dev.vladleesi.braindanceapp.data.auth.SignUpKey
import dev.vladleesi.braindanceapp.data.auth.firstToOffer
import dev.vladleesi.braindanceapp.data.auth.isPlausibleEmail
import dev.vladleesi.braindanceapp.data.profile.ProfileProblem
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileResult
import dev.vladleesi.braindanceapp.data.profile.ProfileRules
import dev.vladleesi.braindanceapp.logger.BLogger
import dev.vladleesi.braindanceapp.ui.profile.ProfileFormProblem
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

    /**
     * The address got a 6-digit code to confirm a sign-up. [signUpKey] belongs to this flow alone: the start, every
     * resend, and the verify send it, so the backend reads only this flow's code. It is kept in memory like the
     * password.
     */
    data class ConfirmEmail(
        val email: String,
        val password: String,
        val signUpKey: String,
    ) : SignInStage {
        // The password is kept for a new code, and the key with it. Neither may reach a log, an error, or a report.
        override fun toString(): String = "ConfirmEmail"
    }

    /**
     * The account exists but its username was not claimed: another account has it, or the request failed. The person
     * chooses another, or leaves it for Settings.
     */
    data object ChooseUsername : SignInStage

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
    /** The username typed on the sign-up form, kept between the steps. It is public and never a secret. */
    val username: String = "",
    /** Why the username was refused, on the sign-up form and on [SignInStage.ChooseUsername]. */
    val usernameProblem: ProfileFormProblem? = null,
) {
    // The address and the username are the person's, so a log line or a test report names neither.
    override fun toString(): String =
        "SignInUiState(stage=$stage, busy=$busy, problem=$problem, notice=$notice, resendSeconds=$resendSeconds, " +
            "usernameProblem=$usernameProblem)"
}

/**
 * The sign-in flow. One action runs at a time: a second tap while one is busy is ignored, so a code or nonce is never
 * spent twice. Platform pieces (Credential Manager, Sign in with Apple, passkeys) come in as lambdas from the screen,
 * since they need the current activity or window.
 *
 * It offers nothing while a session exists: the browser holds one account, and the apps one per install (D24). While
 * the session is not known yet it is busy and takes no command, and it asks the store itself, treating a store it
 * cannot read as signed out. Once the session is signed in, and no action of its own is running, it moves to
 * [SignInStage.Done] and the screen leaves for the next page. An action of its own keeps its result.
 *
 * Signing up with email asks for a username. It is checked here and sent nowhere until the code is accepted, because
 * the start request must not let a stranger test names. Once the backend says the account is new, the account claims
 * the username with the profile's own change, and a failed claim leaves the account in place on
 * [SignInStage.ChooseUsername]. [profiles] is that route.
 */
@Suppress("TooManyFunctions")
class SignInViewModel(
    private val repository: AuthRepository,
    private val profiles: ProfileRepository,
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

    /** Whether a code is being verified. Back does nothing then, since the account may be made while it runs. */
    private var verifying = false

    /** The new account whose username is open, from the answer that made it: the claim is for this account alone. */
    private var accountUserId: String? = null

    /** Whether the typed username was longer than the state keeps, so it is refused and never claimed cut short. */
    private var usernameCut = false

    /**
     * The key of a start that has not been answered yet, with its address: a person who taps Continue again after a
     * timeout sends the same key, so the retry replaces the first code in the same slot. A start for another address
     * makes a new key. The key goes once the code is sent (the step holds it then) and when the person leaves the form.
     */
    private var unansweredStart: UnansweredStart? = null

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
            AuthState.SignedOut -> {
                stopWaiting()
                if (!ownAction && state.value.stage is SignInStage.ChooseUsername) endSession()
            }
            is AuthState.SignedIn -> {
                waiting = false
                if (ownAction) return
                mutableState.update {
                    // Reading the account after sign-in, and saving the username, sign in again with a new label.
                    // That is the same person, so the username step stays. Another account ends this screen.
                    val sameAccount = it.stage is SignInStage.ChooseUsername && account.userId == accountUserId
                    if (it.stage is SignInStage.Done || sameAccount) {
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

    /** The session ended while the account's username was open, so there is nothing to claim it for. */
    private fun endSession() {
        mutableState.update {
            it.copy(
                stage = SignInStage.Options,
                busy = false,
                problem = AuthProblem.SessionEnded,
                usernameProblem = null,
                notice = null,
            )
        }
    }

    private fun stopWaiting() {
        if (!waiting) return
        waiting = false
        if (!ownAction) mutableState.update { it.copy(busy = false) }
    }

    fun show(stage: SignInStage) {
        if (state.value.busy) return
        unansweredStart = null
        mutableState.update { it.copy(stage = stage, problem = null, notice = null) }
    }

    fun onEmailChanged(email: String) {
        mutableState.update { it.copy(email = email.take(MAX_EMAIL_LENGTH), problem = null) }
    }

    /**
     * Keeps the typed username and takes back the reason the last one was refused. Memory is bounded, but a text too
     * long for a username is never cut to a shorter one that would pass: it stays too long, and is refused.
     */
    fun onUsernameChanged(username: String) {
        usernameCut = username.length > USERNAME_MEMORY_LIMIT
        mutableState.update { it.copy(username = username.take(USERNAME_MEMORY_LIMIT), usernameProblem = null) }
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
        // A code being verified may be making the account: Back waits for the answer.
        if (verifying) return true
        // Once the account exists Back means "not now": it never returns to a form that would create it again.
        val previous =
            when (stage) {
                SignInStage.Options, SignInStage.Completing, is SignInStage.Done -> return false
                SignInStage.ChooseUsername -> SignInStage.Done(newUser = true)
                is SignInStage.ConfirmEmail -> SignInStage.EmailSignUp
                SignInStage.ForgotPassword, is SignInStage.ResetPassword -> SignInStage.EmailSignIn
                SignInStage.EmailSignIn, SignInStage.EmailSignUp, is SignInStage.SecondFactor -> SignInStage.Options
            }
        job?.cancel()
        cooldown?.cancel()
        unansweredStart = null
        mutableState.update {
            it.copy(
                stage = previous,
                busy = false,
                problem = null,
                usernameProblem = null,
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

    /**
     * Sends the code for a new account, once the username typed passes the rules here. Only the address and the
     * password go out. The username waits for the code, so asking for a code says nothing about any name. Returns
     * false when nothing was sent: a step is running, or the username was refused, which
     * [SignInUiState.usernameProblem] says. The caller keeps the password then.
     */
    fun signUp(password: String): Boolean {
        val current = state.value
        if (current.busy) return false
        val refused = refusalOf(current.username)
        if (refused != null) {
            mutableState.update { it.copy(usernameProblem = refused) }
            return false
        }
        run {
            val email = state.value.email
            val signUpKey = unansweredStart?.takeIf { it.email == email }?.key ?: SignUpKey.create()
            unansweredStart = UnansweredStart(email, signUpKey)
            when (val sent = repository.emailSignUp(email, password, signUpKey)) {
                is AuthResult.Success -> {
                    unansweredStart = null
                    Outcome.Next(SignInStage.ConfirmEmail(email, password, signUpKey), SignInNotice.CodeSent)
                }
                is AuthResult.Failure -> Outcome.Problem(sent.problem)
            }
        }
        return true
    }

    /**
     * Verifies the code. The username is claimed here and nowhere else, because only the answer to a sign-up's own
     * code says the account is new for the username typed: a Google, passkey, password or second-factor sign-in can say
     * `new_user` too, and has no username to claim. Once the code makes a new account the screen is on
     * [SignInStage.ChooseUsername] and busy, so a person who signed in is never on the code step, and the claim runs
     * from there.
     */
    fun confirmEmail(code: String) =
        run {
            val stage = state.value.stage as? SignInStage.ConfirmEmail ?: return@run Outcome.Stay()
            verifying = true
            val verified =
                try {
                    repository.emailVerify(stage.email, code, stage.signUpKey)
                } finally {
                    verifying = false
                }
            when (verified) {
                is AuthResult.Failure -> Outcome.Problem(verified.problem)
                is AuthResult.Success -> {
                    val step = verified.value
                    val userId = (step as? SignInStep.Done)?.takeIf { it.newUser }?.userId
                    if (userId == null) {
                        verified.toStage()
                    } else {
                        accountUserId = userId
                        cooldown?.cancel()
                        mutableState.update {
                            it.copy(
                                stage = SignInStage.ChooseUsername,
                                busy = true,
                                problem = null,
                                notice = null,
                                resendSeconds = 0,
                            )
                        }
                        claimUsername(userId, readFirst = false)
                    }
                }
            }
        }

    /**
     * Claims the username again after it failed or was left. The profile is read first: when the username typed is
     * already there, from a claim whose answer was lost, the step ends and spends no rename. Another one typed since is
     * sent, because it is what the person asked for last.
     */
    fun saveUsername() {
        val current = state.value
        if (current.stage != SignInStage.ChooseUsername || current.busy) return
        val refused = refusalOf(current.username)
        if (refused != null) {
            mutableState.update { it.copy(usernameProblem = refused) }
            return
        }
        run { accountUserId?.let { claimUsername(it, readFirst = true) } ?: Outcome.Failed(AuthProblem.SessionEnded) }
    }

    private fun refusalOf(username: String): ProfileFormProblem? =
        when {
            usernameCut -> ProfileFormProblem.UsernameInvalid
            username.isBlank() -> ProfileFormProblem.UsernameRequired
            ProfileRules.cleanHandle(username) == null -> ProfileFormProblem.UsernameInvalid
            else -> null
        }

    /**
     * Gives the new account [userId] the username typed, with a change that holds the username and nothing else. The
     * session is compared with [userId] right before each request and again before an answer is used: another account,
     * or none, ends the claim with nothing sent in its name and nothing of the answer kept. A local store that refuses
     * the new name does not undo the claim.
     */
    private suspend fun claimUsername(
        userId: String,
        readFirst: Boolean,
    ): Outcome {
        val username = state.value.username
        val clean = ProfileRules.cleanHandle(username)?.takeUnless { usernameCut }
        if (clean == null) return Outcome.AskUsername(refusalOf(username), problem = null)
        sessionChange(userId)?.let { return it }
        if (readFirst) {
            val own = profiles.mine()
            sessionChange(userId)?.let { return it }
            when (own) {
                is ProfileResult.Failed -> return own.problem.toUsernameOutcome()
                is ProfileResult.Done ->
                    if (own.value.handle.equals(clean, ignoreCase = true)) {
                        return finished(userId, own.value.displayName, own.value.handle)
                    }
            }
            sessionChange(userId)?.let { return it }
        }
        val result = profiles.change(handle = clean)
        sessionChange(userId)?.let { return it }
        return when (result) {
            is ProfileResult.Done -> finished(userId, result.value.displayName, result.value.handle)
            is ProfileResult.Failed -> result.problem.toUsernameOutcome()
        }
    }

    private suspend fun finished(
        userId: String,
        displayName: String?,
        handle: String?,
    ): Outcome {
        val kept = repository.profileSaved(userId, displayName, handle)
        if (kept is AuthResult.Failure) {
            BLogger.warning(message = "The new username could not be kept on this device: ${kept.problem}")
        }
        return Outcome.Next(SignInStage.Done(newUser = true))
    }

    /** Null while [userId] is still the signed-in account. Another account ends the screen, none ends the session. */
    private fun sessionChange(userId: String): Outcome? =
        when (val now = repository.state.value) {
            is AuthState.SignedIn -> if (now.userId == userId) null else Outcome.Next(SignInStage.Done(newUser = false))
            else -> Outcome.Failed(AuthProblem.SessionEnded)
        }

    private fun ProfileProblem.toUsernameOutcome(): Outcome =
        when (this) {
            ProfileProblem.SessionEnded -> Outcome.Failed(AuthProblem.SessionEnded)
            ProfileProblem.HandleTaken, is ProfileProblem.Invalid, ProfileProblem.HandleRequired ->
                Outcome.AskUsername(ProfileFormProblem.UsernameTaken, problem = null)
            is ProfileProblem.RateLimited ->
                Outcome.AskUsername(null, AuthProblem.TooManyAttempts(locked = false, retryAfterSeconds = null))
            ProfileProblem.Network -> Outcome.AskUsername(null, AuthProblem.Network)
            // Unavailable, Unknown, and the answers a claim never gets are one "something went wrong": the account
            // is fine, and nothing says the username is the problem.
            else -> Outcome.AskUsername(null, AuthProblem.Unexpected)
        }

    /** Sends a new code by starting the sign-up again; the backend limits how often. */
    fun resendCode() =
        run {
            if (state.value.resendSeconds > 0) return@run Outcome.Stay()
            val stage = state.value.stage as? SignInStage.ConfirmEmail ?: return@run Outcome.Stay()
            // The same key as the start: the new code replaces the old one in the flow's own slot.
            when (val sent = repository.emailSignUp(stage.email, stage.password, stage.signUpKey)) {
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
                        Outcome.Next(SignInStage.Done(newUser = false))
                    } else {
                        Outcome.Failed(AuthProblem.Expired)
                    }
                is AuthResult.Failure -> Outcome.Failed(done.problem)
            }
        }

    private fun run(action: suspend () -> Outcome) {
        if (state.value.busy) return
        ownAction = true
        mutableState.update { it.copy(busy = true, problem = null, usernameProblem = null, notice = null) }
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
                        is Outcome.AskUsername ->
                            current.copy(
                                stage = SignInStage.ChooseUsername,
                                busy = false,
                                problem = outcome.problem,
                                usernameProblem = outcome.usernameProblem,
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

    private class UnansweredStart(
        val email: String,
        val key: String,
    ) {
        // The key is a secret of the flow and must not reach a log or a test report.
        override fun toString(): String = "UnansweredStart"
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

        /** The account exists and its username is not set: ask for one, with the reason it is not. */
        data class AskUsername(
            val usernameProblem: ProfileFormProblem?,
            val problem: AuthProblem?,
        ) : Outcome

        data class Stay(
            val busy: Boolean = false,
        ) : Outcome
    }
}

private const val RESEND_COOLDOWN_SECONDS = 60

/** The longest username text kept in memory. A longer one is refused, never cut to a shorter name that would pass. */
private const val USERNAME_MEMORY_LIMIT = 256
