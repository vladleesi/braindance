// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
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
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod
import dev.vladleesi.braindanceapp.navigation.PageTitle
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.auth_back_to_options
import dev.vladleesi.braindanceapp.resources.auth_code
import dev.vladleesi.braindanceapp.resources.auth_code_sent
import dev.vladleesi.braindanceapp.resources.auth_completing
import dev.vladleesi.braindanceapp.resources.auth_confirm
import dev.vladleesi.braindanceapp.resources.auth_confirm_email_title
import dev.vladleesi.braindanceapp.resources.auth_continue_apple
import dev.vladleesi.braindanceapp.resources.auth_continue_email
import dev.vladleesi.braindanceapp.resources.auth_continue_google
import dev.vladleesi.braindanceapp.resources.auth_continue_passkey
import dev.vladleesi.braindanceapp.resources.auth_create_account
import dev.vladleesi.braindanceapp.resources.auth_create_account_title
import dev.vladleesi.braindanceapp.resources.auth_display_name
import dev.vladleesi.braindanceapp.resources.auth_email
import dev.vladleesi.braindanceapp.resources.auth_forgot_password
import dev.vladleesi.braindanceapp.resources.auth_have_account
import dev.vladleesi.braindanceapp.resources.auth_new_password
import dev.vladleesi.braindanceapp.resources.auth_no_account
import dev.vladleesi.braindanceapp.resources.auth_password
import dev.vladleesi.braindanceapp.resources.auth_password_reset_done
import dev.vladleesi.braindanceapp.resources.auth_password_rules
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
import dev.vladleesi.braindanceapp.ui.auth.AuthHeading
import dev.vladleesi.braindanceapp.ui.auth.AuthLink
import dev.vladleesi.braindanceapp.ui.auth.AuthPage
import dev.vladleesi.braindanceapp.ui.auth.AuthTextField
import dev.vladleesi.braindanceapp.ui.auth.BROWSER_SIGN_IN_RETURN
import dev.vladleesi.braindanceapp.ui.auth.NoticeText
import dev.vladleesi.braindanceapp.ui.auth.PendingBrowserAuthReturn
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import dev.vladleesi.braindanceapp.ui.auth.ProblemText
import dev.vladleesi.braindanceapp.ui.auth.rememberPlatformCredentials
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.productType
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
    val browserReturn = remember { PendingBrowserAuthReturn.take() }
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
}

/** Email and password: sign-in, sign-up with a code, and password reset. */
internal interface EmailActions {
    fun email(email: String)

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

    override fun email(email: String) = viewModel.onEmailChanged(email)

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
): SignInActions = remember(viewModel, credentials) { BoundSignInActions(viewModel, credentials) }

@Composable
internal fun SignInContent(
    state: SignInUiState,
    actions: SignInActions,
    onBackButtonPressed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthPage(
        title = stringResource(Res.string.auth_sign_in_title),
        onBackButtonPressed = onBackButtonPressed,
        modifier = modifier,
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

@Composable
private fun ColumnScope.OptionsStep(
    state: SignInUiState,
    actions: SignInActions,
) {
    AuthBody(stringResource(Res.string.auth_sign_in_intro))
    ProblemText(state.problem)
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3), modifier = Modifier.fillMaxWidth()) {
        NativeProvider.entries
            .filter { it in actions.nativeProviders || it in actions.redirectProviders }
            .forEach { provider ->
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
        PrimaryButton(
            text = stringResource(Res.string.auth_continue_email),
            onClick = { actions.show(SignInStage.EmailSignIn) },
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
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
    val submit = { if (state.email.isNotBlank() && password.isNotEmpty()) actions.signIn(password) }
    if (state.notice == SignInNotice.PasswordReset) NoticeText(stringResource(Res.string.auth_password_reset_done))
    AuthTextField(
        state.email,
        actions::email,
        stringResource(Res.string.auth_email),
        AuthField.Email,
        enabled = !state.busy,
    )
    AuthTextField(
        value = password,
        onValueChange = { password = it },
        label = stringResource(Res.string.auth_password),
        kind = AuthField.Password,
        imeAction = ImeAction.Done,
        onDone = submit,
        enabled = !state.busy,
    )
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.auth_sign_in_button),
        onClick = submit,
        enabled = state.email.isNotBlank() && password.isNotEmpty(),
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
    AuthLink(stringResource(Res.string.auth_forgot_password), {
        actions.show(SignInStage.ForgotPassword)
    }, enabled = !state.busy)
    AuthLink(
        stringResource(Res.string.auth_no_account),
        { actions.show(SignInStage.EmailSignUp) },
        enabled = !state.busy,
    )
    AuthLink(
        stringResource(Res.string.auth_back_to_options),
        { actions.show(SignInStage.Options) },
        enabled = !state.busy,
    )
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
    AuthHeading(stringResource(Res.string.auth_create_account_title))
    AuthTextField(
        name,
        { name = it },
        stringResource(Res.string.auth_display_name),
        AuthField.Name,
        enabled = !state.busy,
    )
    AuthTextField(
        state.email,
        actions::email,
        stringResource(Res.string.auth_email),
        AuthField.Email,
        enabled = !state.busy,
    )
    AuthTextField(
        value = password,
        onValueChange = { password = it },
        label = stringResource(Res.string.auth_new_password),
        kind = AuthField.NewPassword,
        imeAction = ImeAction.Done,
        onDone = submit,
        enabled = !state.busy,
    )
    AuthBody(stringResource(Res.string.auth_password_rules))
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.auth_create_account),
        onClick = submit,
        enabled = ready,
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
    AuthLink(
        stringResource(Res.string.auth_have_account),
        { actions.show(SignInStage.EmailSignIn) },
        enabled = !state.busy,
    )
}

@Composable
private fun ConfirmEmailStep(
    email: String,
    state: SignInUiState,
    actions: SignInActions,
) {
    var code by rememberSaveable { mutableStateOf("") }
    val submit = { if (code.length >= CODE_LENGTH) actions.confirm(code) }
    AuthHeading(stringResource(Res.string.auth_confirm_email_title))
    AuthBody(stringResource(Res.string.auth_code_sent, email))
    CodeField(code, { code = it }, state.busy, submit)
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.auth_confirm),
        onClick = submit,
        enabled = code.length >= CODE_LENGTH,
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
    AuthLink(stringResource(Res.string.auth_resend_code), actions::resend, enabled = !state.busy)
}

@Composable
private fun ForgotPasswordStep(
    state: SignInUiState,
    actions: SignInActions,
) {
    AuthHeading(stringResource(Res.string.auth_reset_title))
    AuthBody(stringResource(Res.string.auth_reset_intro))
    AuthTextField(
        value = state.email,
        onValueChange = actions::email,
        label = stringResource(Res.string.auth_email),
        kind = AuthField.Email,
        imeAction = ImeAction.Done,
        onDone = { if (state.email.isNotBlank()) actions.startReset() },
        enabled = !state.busy,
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
    var code by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val ready = code.length >= CODE_LENGTH && password.isNotEmpty()
    AuthHeading(stringResource(Res.string.auth_reset_title))
    AuthBody(stringResource(Res.string.auth_code_sent, email))
    CodeField(code, { code = it }, state.busy, onDone = {})
    AuthTextField(
        value = password,
        onValueChange = { password = it },
        label = stringResource(Res.string.auth_new_password),
        kind = AuthField.NewPassword,
        imeAction = ImeAction.Done,
        onDone = { if (ready) actions.reset(code, password) },
        enabled = !state.busy,
    )
    AuthBody(stringResource(Res.string.auth_password_rules))
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.auth_set_new_password),
        onClick = { actions.reset(code, password) },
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
    AuthHeading(stringResource(Res.string.auth_second_factor_title))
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
            var code by rememberSaveable(stage.method) { mutableStateOf("") }
            val ready = if (recovery) code.isNotBlank() else code.length >= CODE_LENGTH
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
                    onDone = { if (ready) actions.verify(code) },
                    enabled = !state.busy,
                )
            } else {
                CodeField(code, { code = it }, state.busy) { if (ready) actions.verify(code) }
            }
            ProblemText(state.problem)
            PrimaryButton(
                text = stringResource(Res.string.auth_verify),
                onClick = { actions.verify(code) },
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

@Composable
private fun CodeField(
    code: String,
    onCodeChange: (String) -> Unit,
    busy: Boolean,
    onDone: () -> Unit,
) {
    AuthTextField(
        value = code,
        // Digits only, at most six: pasted codes with spaces or dashes still work.
        onValueChange = { onCodeChange(it.filter(Char::isDigit).take(CODE_LENGTH)) },
        label = stringResource(Res.string.auth_code),
        kind = AuthField.Code,
        imeAction = ImeAction.Done,
        onDone = onDone,
        enabled = !busy,
    )
}

private const val CODE_LENGTH = 6

@Preview
@Composable
internal fun SignInContentPreview() {
    BraindanceTheme {
        SignInContent(
            state = SignInUiState(),
            actions = PreviewSignInActions,
            onBackButtonPressed = {},
        )
    }
}

private object PreviewSignInActions : SignInActions {
    override val nativeProviders = setOf(NativeProvider.Google, NativeProvider.Apple)
    override val redirectProviders = emptySet<NativeProvider>()
    override val passkeys = true

    override fun provider(provider: NativeProvider) = Unit

    override fun passkey() = Unit

    override fun show(stage: SignInStage) = Unit

    override fun email(email: String) = Unit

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
