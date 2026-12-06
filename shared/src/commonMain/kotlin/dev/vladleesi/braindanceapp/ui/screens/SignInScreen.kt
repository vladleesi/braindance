// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod
import dev.vladleesi.braindanceapp.navigation.PageTitle
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.resources.Res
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
import dev.vladleesi.braindanceapp.resources.auth_display_name
import dev.vladleesi.braindanceapp.resources.auth_email
import dev.vladleesi.braindanceapp.resources.auth_email_placeholder
import dev.vladleesi.braindanceapp.resources.auth_forgot_password
import dev.vladleesi.braindanceapp.resources.auth_legal_signin
import dev.vladleesi.braindanceapp.resources.auth_legal_signup
import dev.vladleesi.braindanceapp.resources.auth_name_hint
import dev.vladleesi.braindanceapp.resources.auth_no_account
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
import dev.vladleesi.braindanceapp.resources.auth_verify
import dev.vladleesi.braindanceapp.ui.auth.AuthBody
import dev.vladleesi.braindanceapp.ui.auth.AuthField
import dev.vladleesi.braindanceapp.ui.auth.AuthLink
import dev.vladleesi.braindanceapp.ui.auth.AuthPage
import dev.vladleesi.braindanceapp.ui.auth.AuthTextField
import dev.vladleesi.braindanceapp.ui.auth.BROWSER_SIGN_IN_RETURN
import dev.vladleesi.braindanceapp.ui.auth.CODE_LENGTH
import dev.vladleesi.braindanceapp.ui.auth.CodeField
import dev.vladleesi.braindanceapp.ui.auth.EmailChip
import dev.vladleesi.braindanceapp.ui.auth.LegalNote
import dev.vladleesi.braindanceapp.ui.auth.NoticeText
import dev.vladleesi.braindanceapp.ui.auth.OrDivider
import dev.vladleesi.braindanceapp.ui.auth.PasswordRequirement
import dev.vladleesi.braindanceapp.ui.auth.PendingBrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import dev.vladleesi.braindanceapp.ui.auth.ProblemText
import dev.vladleesi.braindanceapp.ui.auth.consumeBrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.auth.rememberPlatformCredentials
import dev.vladleesi.braindanceapp.ui.auth.withEmphasis
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.ProjectLinks
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.rememberProjectLinks
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.SignInNotice
import dev.vladleesi.braindanceapp.ui.viewmodels.SignInStage
import dev.vladleesi.braindanceapp.ui.viewmodels.SignInUiState
import dev.vladleesi.braindanceapp.ui.viewmodels.SignInViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun SignInScreen(
    onBackButtonPressed: () -> Unit,
    onSignedIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A page that opened at the return address shows this screen before the handler in BraindanceApp has run, so the
    // screen reads the address itself when no marker is waiting.
    val browserReturn = remember { PendingBrowserAuthReturn.take() ?: consumeBrowserAuthReturn() }
    val viewModel =
        koinViewModel<SignInViewModel> { if (browserReturn != null) parametersOf(browserReturn) else parametersOf() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credentials = rememberPlatformCredentials()
    LaunchedEffect(state.stage) { if (state.stage is SignInStage.Done) onSignedIn() }
    PageTitle(SignInRoute, stringResource(Res.string.auth_sign_in_title))
    SignInContent(
        state = state,
        actions = rememberSignInActions(viewModel, credentials),
        onBackButtonPressed = { if (!viewModel.back()) onBackButtonPressed() },
        modifier = modifier,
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

    fun signUp(
        password: String,
        name: String,
    )

    fun confirm(code: String)

    fun resend()

    fun startReset()

    fun reset(
        code: String,
        password: String,
    )
}

internal interface SecondFactorActions {
    fun chooseFactor(method: SecondFactorMethod)

    fun verify(code: String)

    fun verifyPasskey()
}

/** What the steps can ask for; the screen binds them to the ViewModel and the platform. */
internal interface SignInActions :
    ProviderActions,
    EmailActions,
    SecondFactorActions

@Suppress("TooManyFunctions")
private class BoundSignInActions(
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

    override fun signUp(
        password: String,
        name: String,
    ) = viewModel.signUp(password, name)

    override fun confirm(code: String) = viewModel.confirmEmail(code)

    override fun resend() = viewModel.resendCode()

    override fun startReset() = viewModel.startPasswordReset()

    override fun reset(
        code: String,
        password: String,
    ) = viewModel.resetPassword(code, password)

    override fun chooseFactor(method: SecondFactorMethod) = viewModel.chooseSecondFactor(method)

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
        title = stringResource(state.stage.title()),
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
        }
    }
}

/** The top bar's title: each step names itself, so the page never repeats it in a heading below. */
private fun SignInStage.title() =
    when (this) {
        SignInStage.Options, SignInStage.Completing, is SignInStage.Done -> Res.string.auth_sign_in_title
        SignInStage.EmailSignIn -> Res.string.auth_password_title
        SignInStage.EmailSignUp -> Res.string.auth_create_account_title
        is SignInStage.ConfirmEmail -> Res.string.auth_confirm_email_page
        SignInStage.ForgotPassword, is SignInStage.ResetPassword -> Res.string.auth_reset_title
        is SignInStage.SecondFactor -> Res.string.auth_second_factor_title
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
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4), modifier = Modifier.fillMaxWidth()) {
        AuthTextField(
            value = state.email,
            onValueChange = actions::email,
            label = stringResource(Res.string.auth_email),
            kind = AuthField.Email,
            placeholder = stringResource(Res.string.auth_email_placeholder),
            imeAction = ImeAction.Go,
            onDone = actions::continueEmail,
            enabled = !state.busy,
            invalid = emailProblem,
        )
        if (emailProblem) ProblemText(state.problem)
        PrimaryButton(
            text = stringResource(Res.string.auth_continue),
            onClick = actions::continueEmail,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    val providers = NativeProvider.entries.filter { it in actions.nativeProviders || it in actions.redirectProviders }
    if (providers.isNotEmpty() || actions.passkeys) {
        OrDivider()
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3), modifier = Modifier.fillMaxWidth()) {
            providers.forEach { provider ->
                ProviderButton(
                    text = stringResource(provider.label()),
                    enabled = !state.busy,
                    onClick = { actions.provider(provider) },
                )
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
    var password by remember { mutableStateOf("") }
    val ready = state.email.isNotBlank() && password.isNotEmpty()
    val submit = { if (ready) actions.signIn(password) }
    if (state.notice == SignInNotice.PasswordReset) NoticeText(stringResource(Res.string.auth_password_reset_done))
    EmailChip(state.email, onChange = { actions.show(SignInStage.Options) }, enabled = !state.busy)
    AuthTextField(
        value = password,
        onValueChange = { password = it },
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
        modifier = Modifier.fillMaxWidth(),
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
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val ready = state.email.isNotBlank() && password.isNotEmpty()
    val submit = { if (ready) actions.signUp(password, name) }
    AuthBody(stringResource(Res.string.auth_create_intro))
    EmailChip(state.email, onChange = { actions.show(SignInStage.Options) }, enabled = !state.busy)
    AuthTextField(
        value = name,
        onValueChange = { name = it },
        label = stringResource(Res.string.auth_display_name),
        kind = AuthField.Name,
        optional = true,
        hint = stringResource(Res.string.auth_name_hint),
        enabled = !state.busy,
    )
    NewPasswordField(
        password = password,
        onPasswordChange = { password = it },
        state = state,
        onDone = submit,
    )
    PrimaryButton(
        text = stringResource(Res.string.auth_create_account),
        onClick = submit,
        enabled = ready,
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
    LegalNote(Res.string.auth_legal_signup, actions::openTerms, actions::openPrivacy)
}

/** A new password with its requirement checked as it is typed, and the backend's verdict under it. */
@Composable
private fun NewPasswordField(
    password: String,
    onPasswordChange: (String) -> Unit,
    state: SignInUiState,
    onDone: () -> Unit,
) {
    AuthTextField(
        value = password,
        onValueChange = onPasswordChange,
        label = stringResource(Res.string.auth_password),
        kind = AuthField.NewPassword,
        imeAction = ImeAction.Done,
        onDone = onDone,
        enabled = !state.busy,
        invalid = state.problem != null,
    )
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space1), modifier = Modifier.fillMaxWidth()) {
        PasswordRequirement(
            text = stringResource(Res.string.auth_password_rule_length),
            met = password.length >= MIN_PASSWORD_LENGTH,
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

/** The backend's minimum, for the live check; it counts after normalizing and is the one that decides. */
private const val MIN_PASSWORD_LENGTH = 15
private const val PREVIEW_EMAIL = "you@example.com"

@Composable
private fun ConfirmEmailStep(
    email: String,
    state: SignInUiState,
    actions: SignInActions,
) {
    // Not saved with the screen's state: a code is for one use and should not outlive this composition.
    var code by remember { mutableStateOf("") }
    val submit = { if (code.length == CODE_LENGTH) actions.confirm(code) }
    AuthBody(withEmphasis(Res.string.auth_code_sent, email))
    CodeField(code, { code = it }, state.busy, state.problem != null, submit)
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.auth_confirm),
        onClick = submit,
        enabled = code.length == CODE_LENGTH,
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
    if (state.resendSeconds > 0) {
        AuthBody(stringResource(Res.string.auth_code_wait, state.resendSeconds.asClock()))
    } else {
        AuthBody(stringResource(Res.string.auth_code_ready))
        AuthLink(stringResource(Res.string.auth_resend_code), actions::resend, enabled = !state.busy)
    }
    AuthLink(
        stringResource(Res.string.auth_different_email),
        { actions.show(SignInStage.Options) },
        enabled = !state.busy,
    )
}

/** Seconds as `m:ss`, like the countdown in the guide. */
internal fun Int.asClock(): String =
    "${this / SECONDS_PER_MINUTE}:${(this % SECONDS_PER_MINUTE).toString().padStart(2, '0')}"

private const val SECONDS_PER_MINUTE = 60

@Composable
private fun ForgotPasswordStep(
    state: SignInUiState,
    actions: SignInActions,
) {
    AuthBody(stringResource(Res.string.auth_reset_intro))
    AuthTextField(
        value = state.email,
        onValueChange = actions::email,
        label = stringResource(Res.string.auth_email),
        kind = AuthField.Email,
        placeholder = stringResource(Res.string.auth_email_placeholder),
        imeAction = ImeAction.Done,
        onDone = { if (state.email.isNotBlank()) actions.startReset() },
        enabled = !state.busy,
        invalid = state.problem != null,
        autofocus = true,
    )
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.auth_send_code),
        onClick = actions::startReset,
        enabled = state.email.isNotBlank(),
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ResetPasswordStep(
    email: String,
    state: SignInUiState,
    actions: SignInActions,
) {
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val ready = code.length == CODE_LENGTH && password.isNotEmpty()
    val submit = { if (ready) actions.reset(code, password) }
    AuthBody(withEmphasis(Res.string.auth_code_sent, email))
    CodeField(code, { code = it }, state.busy, state.problem != null, onDone = {})
    NewPasswordField(password = password, onPasswordChange = { password = it }, state = state, onDone = submit)
    PrimaryButton(
        text = stringResource(Res.string.auth_set_new_password),
        onClick = submit,
        enabled = ready,
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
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
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SecondFactorMethod.AuthenticatorApp, SecondFactorMethod.RecoveryCode -> {
            val recovery = stage.method == SecondFactorMethod.RecoveryCode
            var code by remember(stage.method) { mutableStateOf("") }
            val ready = if (recovery) code.isNotBlank() else code.length == CODE_LENGTH
            val submit = { if (ready) actions.verify(code) }
            AuthBody(
                stringResource(
                    if (recovery) Res.string.auth_second_factor_recovery else Res.string.auth_second_factor_app,
                ),
            )
            if (recovery) {
                AuthTextField(
                    value = code,
                    onValueChange = { code = it },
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
                    { code = it },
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
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    stage.methods
        .filter { it != stage.method && (it != SecondFactorMethod.Passkey || actions.passkeys) }
        .sortedBy { it.ordinal }
        .forEach { method ->
            AuthLink(stringResource(method.switchLabel()), { actions.chooseFactor(method) }, enabled = !state.busy)
        }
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
internal fun SignInConfirmEmailPreview() {
    SignInPreview(
        SignInUiState(
            stage = SignInStage.ConfirmEmail(PREVIEW_EMAIL, "", null),
            email = PREVIEW_EMAIL,
            resendSeconds = 42,
        ),
    )
}

@Composable
private fun SignInPreview(state: SignInUiState) {
    BraindanceTheme {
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

    override fun signUp(
        password: String,
        name: String,
    ) = Unit

    override fun confirm(code: String) = Unit

    override fun resend() = Unit

    override fun startReset() = Unit

    override fun reset(
        code: String,
        password: String,
    ) = Unit

    override fun chooseFactor(method: SecondFactorMethod) = Unit

    override fun verify(code: String) = Unit

    override fun verifyPasskey() = Unit
}
