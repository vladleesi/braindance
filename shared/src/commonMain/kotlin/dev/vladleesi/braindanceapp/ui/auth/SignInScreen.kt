// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.CODE_LENGTH
import dev.vladleesi.braindanceapp.data.auth.MIN_PASSWORD_LENGTH
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.account_save
import dev.vladleesi.braindanceapp.resources.auth_choose_username_intro
import dev.vladleesi.braindanceapp.resources.auth_choose_username_title
import dev.vladleesi.braindanceapp.resources.auth_code_ready
import dev.vladleesi.braindanceapp.resources.auth_code_sent
import dev.vladleesi.braindanceapp.resources.auth_code_wait
import dev.vladleesi.braindanceapp.resources.auth_completing
import dev.vladleesi.braindanceapp.resources.auth_confirm
import dev.vladleesi.braindanceapp.resources.auth_confirm_email_page
import dev.vladleesi.braindanceapp.resources.auth_continue
import dev.vladleesi.braindanceapp.resources.auth_continue_apple
import dev.vladleesi.braindanceapp.resources.auth_continue_google
import dev.vladleesi.braindanceapp.resources.auth_continue_passkey
import dev.vladleesi.braindanceapp.resources.auth_create_account
import dev.vladleesi.braindanceapp.resources.auth_create_account_title
import dev.vladleesi.braindanceapp.resources.auth_create_intro
import dev.vladleesi.braindanceapp.resources.auth_different_email
import dev.vladleesi.braindanceapp.resources.auth_email
import dev.vladleesi.braindanceapp.resources.auth_email_placeholder
import dev.vladleesi.braindanceapp.resources.auth_forgot_password
import dev.vladleesi.braindanceapp.resources.auth_kicker
import dev.vladleesi.braindanceapp.resources.auth_legal_signin
import dev.vladleesi.braindanceapp.resources.auth_legal_signup
import dev.vladleesi.braindanceapp.resources.auth_no_account
import dev.vladleesi.braindanceapp.resources.auth_not_now
import dev.vladleesi.braindanceapp.resources.auth_password
import dev.vladleesi.braindanceapp.resources.auth_password_reset_done
import dev.vladleesi.braindanceapp.resources.auth_password_rule_hint
import dev.vladleesi.braindanceapp.resources.auth_password_rule_length
import dev.vladleesi.braindanceapp.resources.auth_password_title
import dev.vladleesi.braindanceapp.resources.auth_recovery_code
import dev.vladleesi.braindanceapp.resources.auth_resend_code
import dev.vladleesi.braindanceapp.resources.auth_reset_intro
import dev.vladleesi.braindanceapp.resources.auth_reset_title
import dev.vladleesi.braindanceapp.resources.auth_second_factor_app
import dev.vladleesi.braindanceapp.resources.auth_second_factor_passkey
import dev.vladleesi.braindanceapp.resources.auth_second_factor_recovery
import dev.vladleesi.braindanceapp.resources.auth_second_factor_title
import dev.vladleesi.braindanceapp.resources.auth_send_code
import dev.vladleesi.braindanceapp.resources.auth_set_new_password
import dev.vladleesi.braindanceapp.resources.auth_sign_in_button
import dev.vladleesi.braindanceapp.resources.auth_sign_in_intro
import dev.vladleesi.braindanceapp.resources.auth_sign_in_title
import dev.vladleesi.braindanceapp.resources.auth_use_app
import dev.vladleesi.braindanceapp.resources.auth_use_passkey
import dev.vladleesi.braindanceapp.resources.auth_use_recovery
import dev.vladleesi.braindanceapp.resources.auth_username
import dev.vladleesi.braindanceapp.resources.auth_username_hint
import dev.vladleesi.braindanceapp.resources.auth_username_invalid
import dev.vladleesi.braindanceapp.resources.auth_username_required
import dev.vladleesi.braindanceapp.resources.auth_username_taken
import dev.vladleesi.braindanceapp.resources.auth_verify
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.ProjectLinks
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.rememberProjectLinks
import dev.vladleesi.braindanceapp.ui.profile.ProfileFormProblem
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.asClock
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SignInScreen(
    onBackButtonPressed: () -> Unit,
    onSignedIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val credentials = rememberPlatformCredentials()
    val viewModel = koinViewModel<SignInViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.stage) { if (state.stage is SignInStage.Done) onSignedIn() }
    HoldBackWhileConfirming(state, viewModel)
    SignInContent(
        state = state,
        actions = rememberSignInActions(viewModel, credentials),
        onBackButtonPressed = { if (!viewModel.back()) onBackButtonPressed() },
        modifier = modifier,
    )
}

/**
 * While the code is checked, the system's Back follows the view model like the arrow at the top. Leaving the screen
 * would drop the answer that may just have made the account.
 */
@Composable
internal fun HoldBackWhileConfirming(
    state: SignInUiState,
    viewModel: SignInViewModel,
) {
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.busy && state.stage is SignInStage.ConfirmEmail,
        onBackCompleted = { viewModel.back() },
    )
}

/** The first step: which ways to sign in this platform offers, and moving between steps. */
internal interface ProviderActions {
    val nativeProviders: Set<NativeProvider>
    val redirectProviders: Set<NativeProvider>
    val passkeys: Boolean

    fun provider(provider: NativeProvider)

    fun passkey()

    fun show(stage: SignInStage)

    fun openTerms()

    fun openPrivacy()
}

/** Email and password: sign-in, sign-up with a code, and password reset. */
internal interface EmailActions {
    fun email(email: String)

    /** The address is typed: on to the password. Whether it has an account is never asked. */
    fun continueEmail()

    fun signIn(password: String)

    /** Sends the code for a new account. False when the username was refused, and the form keeps what was typed. */
    fun signUp(password: String): Boolean

    fun confirm(code: String)

    fun resend()

    fun startReset()

    fun reset(
        code: String,
        password: String,
    )
}

/** The username a new account chooses: typed on the sign-up form, then claimed once the code is accepted. */
internal interface UsernameActions {
    /** The username typed on the sign-up form or the choose-a-username step. */
    fun username(username: String)

    /** Claims the username again from the choose-a-username step. */
    fun saveUsername()

    /** Leaves the choose-a-username step for later: the account stays, and Settings can set the username. */
    fun notNow()
}

internal interface SecondFactorActions {
    fun chooseFactor(method: SecondFactorMethod)

    /** Starts an email to support, for someone who lost every second factor. */
    fun emailSupport()

    fun verify(code: String)

    fun verifyPasskey()
}

/** What the steps can ask for; the screen binds them to the ViewModel and the platform. */
internal interface SignInActions :
    ProviderActions,
    EmailActions,
    UsernameActions,
    SecondFactorActions

@Suppress("TooManyFunctions")
internal class BoundSignInActions(
    private val viewModel: SignInViewModel,
    private val credentials: PlatformCredentials,
    private val links: ProjectLinks,
) : SignInActions {
    override val nativeProviders = credentials.nativeProviders
    override val redirectProviders = credentials.redirectProviders
    override val passkeys = credentials.supportsPasskeys

    override fun provider(provider: NativeProvider) {
        if (provider in credentials.nativeProviders) {
            viewModel.signInWith(provider) { nonce -> credentials.credential(provider, nonce) }
        } else {
            viewModel.signInInBrowser(provider, BROWSER_SIGN_IN_RETURN, credentials::redirect)
        }
    }

    override fun passkey() = viewModel.signInWithPasskey(credentials::getPasskey)

    override fun show(stage: SignInStage) = viewModel.show(stage)

    override fun openTerms() = links.openTerms()

    override fun openPrivacy() = links.openPrivacyPolicy()

    override fun email(email: String) = viewModel.onEmailChanged(email)

    override fun continueEmail() = viewModel.continueWithEmail()

    override fun signIn(password: String) = viewModel.signInWithPassword(password)

    override fun username(username: String) = viewModel.onUsernameChanged(username)

    override fun signUp(password: String) = viewModel.signUp(password)

    override fun saveUsername() = viewModel.saveUsername()

    override fun notNow() {
        viewModel.back()
    }

    override fun confirm(code: String) = viewModel.confirmEmail(code)

    override fun resend() = viewModel.resendCode()

    override fun startReset() = viewModel.startPasswordReset()

    override fun reset(
        code: String,
        password: String,
    ) = viewModel.resetPassword(code, password)

    override fun chooseFactor(method: SecondFactorMethod) = viewModel.chooseSecondFactor(method)

    override fun emailSupport() = links.emailSupport()

    override fun verify(code: String) = viewModel.verifySecondFactor(code)

    override fun verifyPasskey() = viewModel.verifySecondFactorWithPasskey(credentials::getPasskey)
}

@Composable
private fun rememberSignInActions(
    viewModel: SignInViewModel,
    credentials: PlatformCredentials,
): SignInActions {
    val links = rememberProjectLinks()
    return remember(viewModel, credentials, links) { BoundSignInActions(viewModel, credentials, links) }
}

@Composable
internal fun SignInContent(
    state: SignInUiState,
    actions: SignInActions,
    onBackButtonPressed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthPage(
        // The account is made and the username is being claimed: the page still reads as signing in, not as a question.
        title =
            stringResource(if (state.stage.isClaiming(state)) Res.string.auth_sign_in_title else state.stage.title()),
        kicker = stringResource(Res.string.auth_kicker),
        onBackButtonPressed = onBackButtonPressed,
        modifier = modifier,
        contentWidth = Dimens.authFormWidth,
    ) {
        when (val stage = state.stage) {
            SignInStage.Options -> OptionsStep(state, actions)
            SignInStage.Completing, is SignInStage.Done -> AuthBody(stringResource(Res.string.auth_completing))
            SignInStage.EmailSignIn -> EmailSignInStep(state, actions)
            SignInStage.EmailSignUp -> EmailSignUpStep(state, actions)
            is SignInStage.ConfirmEmail -> ConfirmEmailStep(stage.email, state, actions)
            SignInStage.ForgotPassword -> ForgotPasswordStep(state, actions)
            is SignInStage.ResetPassword -> ResetPasswordStep(stage.email, state, actions)
            is SignInStage.SecondFactor -> SecondFactorStep(stage, state, actions)
            SignInStage.ChooseUsername -> ChooseUsernameStep(state, actions)
        }
    }
}

private fun SignInStage.isClaiming(state: SignInUiState) = this == SignInStage.ChooseUsername && state.busy

/** The top bar's title: each step names itself, so the page never repeats it in a heading below. */
private fun SignInStage.title() =
    when (this) {
        SignInStage.Options, SignInStage.Completing, is SignInStage.Done -> Res.string.auth_sign_in_title
        SignInStage.EmailSignIn -> Res.string.auth_password_title
        SignInStage.EmailSignUp -> Res.string.auth_create_account_title
        is SignInStage.ConfirmEmail -> Res.string.auth_confirm_email_page
        SignInStage.ForgotPassword, is SignInStage.ResetPassword -> Res.string.auth_reset_title
        is SignInStage.SecondFactor -> Res.string.auth_second_factor_title
        SignInStage.ChooseUsername -> Res.string.auth_choose_username_title
    }

@Composable
private fun ColumnScope.OptionsStep(
    state: SignInUiState,
    actions: SignInActions,
) {
    val emailProblem = state.problem == AuthProblem.InvalidEmail
    AuthBody(stringResource(Res.string.auth_sign_in_intro))
    // A failed or unfinished provider sign-in is about the page, not the address field.
    if (!emailProblem) ProblemText(state.problem)
    val email = rememberReportedTextFieldState(state.email, actions::email)
    val continueEmail = {
        email.report()
        actions.continueEmail()
    }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4), modifier = Modifier.fillMaxWidth()) {
        AuthTextField(
            state = email.state,
            label = stringResource(Res.string.auth_email),
            kind = AuthField.Email,
            placeholder = stringResource(Res.string.auth_email_placeholder),
            imeAction = ImeAction.Go,
            onDone = continueEmail,
            enabled = !state.busy,
            invalid = emailProblem,
        )
        if (emailProblem) ProblemText(state.problem)
        PrimaryButton(
            text = stringResource(Res.string.auth_continue),
            onClick = continueEmail,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
        )
    }
    val providers = NativeProvider.entries.filter { it in actions.nativeProviders || it in actions.redirectProviders }
    if (providers.isNotEmpty() || actions.passkeys) {
        OrDivider()
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3), modifier = Modifier.fillMaxWidth()) {
            providers.forEach { provider ->
                val text = stringResource(provider.label())
                val onClick = { actions.provider(provider) }
                when (provider) {
                    // Google's branding guidelines set how its button looks.
                    NativeProvider.Google ->
                        GoogleSignInButton(text, onClick, Modifier.fillMaxWidth(), enabled = !state.busy)
                    NativeProvider.Apple -> ProviderButton(text = text, enabled = !state.busy, onClick = onClick)
                }
            }
            if (actions.passkeys) {
                ProviderButton(
                    text = stringResource(Res.string.auth_continue_passkey),
                    enabled = !state.busy,
                    onClick = actions::passkey,
                )
            }
        }
    }
    LegalNote(Res.string.auth_legal_signin, actions::openTerms, actions::openPrivacy)
}

@Composable
private fun ProviderButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TonalButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(text = text, style = productType.label)
    }
}

private fun NativeProvider.label() =
    when (this) {
        NativeProvider.Google -> Res.string.auth_continue_google
        NativeProvider.Apple -> Res.string.auth_continue_apple
    }

@Composable
private fun EmailSignInStep(
    state: SignInUiState,
    actions: SignInActions,
) {
    val password = remember { TextFieldState() }
    val ready = state.email.isNotBlank() && password.text.isNotEmpty()
    val submit = { if (ready) actions.signIn(password.text.toString()) }
    if (state.notice == SignInNotice.PasswordReset) NoticeText(stringResource(Res.string.auth_password_reset_done))
    EmailChip(state.email, onChange = { actions.show(SignInStage.Options) }, enabled = !state.busy)
    AuthTextField(
        state = password,
        label = stringResource(Res.string.auth_password),
        kind = AuthField.Password,
        imeAction = ImeAction.Done,
        onDone = submit,
        enabled = !state.busy,
        invalid = state.problem != null,
        autofocus = true,
        labelAction = {
            AuthLink(
                stringResource(Res.string.auth_forgot_password),
                { actions.show(SignInStage.ForgotPassword) },
                enabled = !state.busy,
            )
        },
    )
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.auth_sign_in_button),
        onClick = submit,
        enabled = ready,
        loading = state.busy,
        modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
    )
    // Nothing here says whether the address has an account: someone new picks this, and a returning person is not told.
    TonalButton(
        onClick = { actions.show(SignInStage.EmailSignUp) },
        enabled = !state.busy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = stringResource(Res.string.auth_no_account), style = productType.label)
    }
}

@Composable
private fun EmailSignUpStep(
    state: SignInUiState,
    actions: SignInActions,
) {
    val username = rememberReportedTextFieldState(state.username, actions::username)
    val password = remember { TextFieldState() }
    val ready = state.email.isNotBlank() && password.text.isNotEmpty()
    val usernameFocus = remember { FocusRequester() }
    // A refused username takes focus so the person lands on the field to fix. The password stays as typed.
    LaunchedEffect(state.usernameProblem) { if (state.usernameProblem != null) usernameFocus.requestFocus() }
    val submit: () -> Unit = {
        username.report()
        if (ready) actions.signUp(password.text.toString())
    }
    AuthBody(stringResource(Res.string.auth_create_intro))
    EmailChip(state.email, onChange = { actions.show(SignInStage.Options) }, enabled = !state.busy)
    UsernameField(username, state, focusRequester = usernameFocus)
    NewPasswordField(password = password, state = state, onDone = submit)
    PrimaryButton(
        text = stringResource(Res.string.auth_create_account),
        onClick = submit,
        enabled = ready,
        loading = state.busy,
        modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
    )
    LegalNote(Res.string.auth_legal_signup, actions::openTerms, actions::openPrivacy)
}

/** The username with its rule under it, and under that the reason it was refused. */
@Composable
private fun UsernameField(
    username: ReportedTextFieldState,
    state: SignInUiState,
    focusRequester: FocusRequester,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
    autofocus: Boolean = false,
) {
    AuthTextField(
        state = username.state,
        label = stringResource(Res.string.auth_username),
        kind = AuthField.Handle,
        leading = "@",
        hint = stringResource(Res.string.auth_username_hint),
        imeAction = imeAction,
        onDone = onDone,
        enabled = !state.busy,
        invalid = state.usernameProblem != null,
        autofocus = autofocus,
        focusRequester = focusRequester,
    )
    state.usernameProblem?.message()?.let { FieldProblemText(stringResource(it)) }
}

private fun ProfileFormProblem.message(): StringResource? =
    when (this) {
        ProfileFormProblem.UsernameRequired -> Res.string.auth_username_required
        ProfileFormProblem.UsernameInvalid -> Res.string.auth_username_invalid
        ProfileFormProblem.UsernameTaken -> Res.string.auth_username_taken
        else -> null
    }

/**
 * The account exists and has no username yet: a failed claim, or one still running. While it runs the step only says
 * the sign-in is finishing, so a claim that works never shows a question. The typed name is kept for the next try.
 */
@Composable
private fun ChooseUsernameStep(
    state: SignInUiState,
    actions: SignInActions,
) {
    if (state.busy) {
        AuthBody(stringResource(Res.string.auth_completing))
        return
    }
    val username = rememberReportedTextFieldState(state.username, actions::username)
    val focus = remember { FocusRequester() }
    LaunchedEffect(state.usernameProblem) { if (state.usernameProblem != null) focus.requestFocus() }
    val save = {
        username.report()
        actions.saveUsername()
    }
    AuthBody(stringResource(Res.string.auth_choose_username_intro))
    UsernameField(username, state, focus, imeAction = ImeAction.Done, onDone = save, autofocus = true)
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.account_save),
        onClick = save,
        modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
    )
    AuthLink(stringResource(Res.string.auth_not_now), actions::notNow)
}

/** A new password with its requirement checked as it is typed, and the backend's verdict under it. */
@Composable
private fun NewPasswordField(
    password: TextFieldState,
    state: SignInUiState,
    onDone: () -> Unit,
) {
    AuthTextField(
        state = password,
        label = stringResource(Res.string.auth_password),
        kind = AuthField.NewPassword,
        imeAction = ImeAction.Done,
        onDone = onDone,
        enabled = !state.busy,
        invalid = state.problem != null,
    )
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space1), modifier = Modifier.fillMaxWidth()) {
        PasswordRequirement(
            text = stringResource(Res.string.auth_password_rule_length, MIN_PASSWORD_LENGTH),
            met = password.text.length >= MIN_PASSWORD_LENGTH,
        )
        Text(
            text = stringResource(Res.string.auth_password_rule_hint),
            style = productType.label,
            color = textMuted,
            modifier = Modifier.padding(start = Dimens.space6),
        )
    }
    ProblemText(state.problem)
}

private const val PREVIEW_EMAIL = "you@example.com"
private const val PREVIEW_USERNAME = "ann_plays"

@Composable
private fun ConfirmEmailStep(
    email: String,
    state: SignInUiState,
    actions: SignInActions,
) {
    // Not saved with the screen's state: a code is for one use and should not outlive this composition.
    val code = remember { TextFieldState() }
    val submit = { if (code.text.length == CODE_LENGTH) actions.confirm(code.text.toString()) }
    AuthBody(withEmphasis(Res.string.auth_code_sent, email))
    CodeField(code, state.busy, state.problem != null, submit)
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.auth_confirm),
        onClick = submit,
        enabled = code.text.length == CODE_LENGTH,
        loading = state.busy,
        modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
    )
    if (state.resendSeconds > 0) {
        AuthBody(stringResource(Res.string.auth_code_wait, state.resendSeconds.asClock()))
    } else {
        AuthBody(stringResource(Res.string.auth_code_ready))
    }
    AuthLinkGroup {
        if (state.resendSeconds == 0) {
            AuthLink(stringResource(Res.string.auth_resend_code), actions::resend, enabled = !state.busy)
        }
        AuthLink(
            stringResource(Res.string.auth_different_email),
            { actions.show(SignInStage.Options) },
            enabled = !state.busy,
        )
    }
}

@Composable
private fun ForgotPasswordStep(
    state: SignInUiState,
    actions: SignInActions,
) {
    AuthBody(stringResource(Res.string.auth_reset_intro))
    val email = rememberReportedTextFieldState(state.email, actions::email)
    val sendCode = {
        if (email.state.text.isNotBlank()) {
            email.report()
            actions.startReset()
        }
    }
    AuthTextField(
        state = email.state,
        label = stringResource(Res.string.auth_email),
        kind = AuthField.Email,
        placeholder = stringResource(Res.string.auth_email_placeholder),
        imeAction = ImeAction.Done,
        onDone = sendCode,
        enabled = !state.busy,
        invalid = state.problem != null,
        autofocus = true,
    )
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.auth_send_code),
        onClick = sendCode,
        enabled = email.state.text.isNotBlank(),
        loading = state.busy,
        modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
    )
}

@Composable
private fun ResetPasswordStep(
    email: String,
    state: SignInUiState,
    actions: SignInActions,
) {
    val code = remember { TextFieldState() }
    val password = remember { TextFieldState() }
    val ready = code.text.length == CODE_LENGTH && password.text.isNotEmpty()
    val submit = { if (ready) actions.reset(code.text.toString(), password.text.toString()) }
    AuthBody(withEmphasis(Res.string.auth_code_sent, email))
    CodeField(code, state.busy, state.problem != null, onDone = {})
    NewPasswordField(password = password, state = state, onDone = submit)
    PrimaryButton(
        text = stringResource(Res.string.auth_set_new_password),
        onClick = submit,
        enabled = ready,
        loading = state.busy,
        modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
    )
}

@Composable
private fun SecondFactorStep(
    stage: SignInStage.SecondFactor,
    state: SignInUiState,
    actions: SignInActions,
) {
    when (stage.method) {
        SecondFactorMethod.Passkey -> {
            AuthBody(stringResource(Res.string.auth_second_factor_passkey))
            ProblemText(state.problem)
            PrimaryButton(
                text = stringResource(Res.string.auth_use_passkey),
                onClick = actions::verifyPasskey,
                loading = state.busy,
                modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
            )
        }
        SecondFactorMethod.AuthenticatorApp, SecondFactorMethod.RecoveryCode -> {
            val recovery = stage.method == SecondFactorMethod.RecoveryCode
            val code = remember(stage.method) { TextFieldState() }
            val ready = if (recovery) code.text.isNotBlank() else code.text.length == CODE_LENGTH
            val submit = { if (ready) actions.verify(code.text.toString()) }
            AuthBody(
                stringResource(
                    if (recovery) Res.string.auth_second_factor_recovery else Res.string.auth_second_factor_app,
                ),
            )
            if (recovery) {
                AuthTextField(
                    state = code,
                    label = stringResource(Res.string.auth_recovery_code),
                    kind = AuthField.RecoveryCode,
                    imeAction = ImeAction.Done,
                    onDone = submit,
                    enabled = !state.busy,
                    invalid = state.problem != null,
                )
            } else {
                CodeField(
                    code,
                    state.busy,
                    state.problem != null,
                    submit,
                )
            }
            ProblemText(state.problem)
            PrimaryButton(
                text = stringResource(Res.string.auth_verify),
                onClick = submit,
                enabled = ready,
                loading = state.busy,
                modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
            )
        }
    }
    val others =
        stage.methods
            .filter { it != stage.method && (it != SecondFactorMethod.Passkey || actions.passkeys) }
            .sortedBy { it.ordinal }
    if (others.isNotEmpty()) {
        AuthLinkGroup {
            others.forEach { method ->
                AuthLink(stringResource(method.switchLabel()), { actions.chooseFactor(method) }, enabled = !state.busy)
            }
        }
    }
    // Whatever the method, someone who lost every factor needs a way out that is not a button on this page.
    SupportNote(actions::emailSupport)
}

private fun SecondFactorMethod.switchLabel() =
    when (this) {
        SecondFactorMethod.AuthenticatorApp -> Res.string.auth_use_app
        SecondFactorMethod.RecoveryCode -> Res.string.auth_use_recovery
        SecondFactorMethod.Passkey -> Res.string.auth_use_passkey
    }

@Preview
@Composable
internal fun SignInContentPreview() {
    SignInPreview(SignInUiState())
}

@Preview
@Composable
internal fun SignInPasswordPreview() {
    SignInPreview(
        SignInUiState(
            stage = SignInStage.EmailSignIn,
            email = PREVIEW_EMAIL,
            problem = AuthProblem.InvalidCredentials,
        ),
    )
}

@Preview
@Composable
internal fun SignInCreateAccountPreview() {
    SignInPreview(SignInUiState(stage = SignInStage.EmailSignUp, email = PREVIEW_EMAIL))
}

@Preview
@Composable
internal fun SignInCreateAccountLightPreview() {
    SignInPreview(
        SignInUiState(stage = SignInStage.EmailSignUp, email = PREVIEW_EMAIL, username = PREVIEW_USERNAME),
        dark = false,
    )
}

@Preview
@Composable
internal fun SignInUsernameProblemPreview() {
    SignInPreview(
        SignInUiState(
            stage = SignInStage.EmailSignUp,
            email = PREVIEW_EMAIL,
            username = "ab",
            usernameProblem = ProfileFormProblem.UsernameInvalid,
        ),
    )
}

@Preview
@Composable
internal fun SignInUsernameProblemLightPreview() {
    SignInPreview(
        SignInUiState(
            stage = SignInStage.EmailSignUp,
            email = PREVIEW_EMAIL,
            username = "ab",
            usernameProblem = ProfileFormProblem.UsernameInvalid,
        ),
        dark = false,
    )
}

@Preview
@Composable
internal fun SignInChooseUsernameLightPreview() {
    SignInPreview(
        SignInUiState(
            stage = SignInStage.ChooseUsername,
            username = PREVIEW_USERNAME,
            usernameProblem = ProfileFormProblem.UsernameTaken,
        ),
        dark = false,
    )
}

@Preview
@Composable
internal fun SignInChooseUsernamePreview() {
    SignInPreview(
        SignInUiState(
            stage = SignInStage.ChooseUsername,
            username = PREVIEW_USERNAME,
            usernameProblem = ProfileFormProblem.UsernameTaken,
        ),
    )
}

@Preview
@Composable
internal fun SignInConfirmEmailPreview() {
    SignInPreview(
        SignInUiState(
            stage = SignInStage.ConfirmEmail(PREVIEW_EMAIL, "", signUpKey = ""),
            email = PREVIEW_EMAIL,
            resendSeconds = 42,
        ),
    )
}

@Preview
@Composable
internal fun SignInSecondFactorPreview() {
    SignInPreview(
        SignInUiState(
            stage =
                SignInStage.SecondFactor(
                    mfaToken = null,
                    methods = SecondFactorMethod.entries.toSet(),
                    method = SecondFactorMethod.AuthenticatorApp,
                ),
        ),
    )
}

@Composable
private fun SignInPreview(
    state: SignInUiState,
    dark: Boolean = true,
) {
    BraindanceTheme(darkTheme = dark) {
        SignInContent(state = state, actions = PreviewSignInActions, onBackButtonPressed = {})
    }
}

private object PreviewSignInActions : SignInActions {
    override val nativeProviders = setOf(NativeProvider.Google)
    override val redirectProviders = emptySet<NativeProvider>()
    override val passkeys = true

    override fun provider(provider: NativeProvider) = Unit

    override fun passkey() = Unit

    override fun show(stage: SignInStage) = Unit

    override fun openTerms() = Unit

    override fun openPrivacy() = Unit

    override fun email(email: String) = Unit

    override fun continueEmail() = Unit

    override fun signIn(password: String) = Unit

    override fun username(username: String) = Unit

    override fun signUp(password: String) = true

    override fun saveUsername() = Unit

    override fun notNow() = Unit

    override fun confirm(code: String) = Unit

    override fun resend() = Unit

    override fun startReset() = Unit

    override fun reset(
        code: String,
        password: String,
    ) = Unit

    override fun chooseFactor(method: SecondFactorMethod) = Unit

    override fun emailSupport() = Unit

    override fun verify(code: String) = Unit

    override fun verifyPasskey() = Unit
}
