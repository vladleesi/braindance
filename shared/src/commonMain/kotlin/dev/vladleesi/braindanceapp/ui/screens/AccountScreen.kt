// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.IdentityProvider
import dev.vladleesi.braindanceapp.data.auth.LinkedIdentity
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.Passkey
import dev.vladleesi.braindanceapp.navigation.PageTitle
import dev.vladleesi.braindanceapp.navigation.routes.AccountRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.account_add_email
import dev.vladleesi.braindanceapp.resources.account_add_passkey
import dev.vladleesi.braindanceapp.resources.account_authenticator
import dev.vladleesi.braindanceapp.resources.account_authenticator_key
import dev.vladleesi.braindanceapp.resources.account_authenticator_off
import dev.vladleesi.braindanceapp.resources.account_authenticator_on
import dev.vladleesi.braindanceapp.resources.account_authenticator_setup
import dev.vladleesi.braindanceapp.resources.account_authenticator_setup_intro
import dev.vladleesi.braindanceapp.resources.account_authenticator_turn_off
import dev.vladleesi.braindanceapp.resources.account_cancel
import dev.vladleesi.braindanceapp.resources.account_confirm_identity
import dev.vladleesi.braindanceapp.resources.account_copied
import dev.vladleesi.braindanceapp.resources.account_copy
import dev.vladleesi.braindanceapp.resources.account_delete
import dev.vladleesi.braindanceapp.resources.account_delete_button
import dev.vladleesi.braindanceapp.resources.account_delete_confirm
import dev.vladleesi.braindanceapp.resources.account_devices
import dev.vladleesi.braindanceapp.resources.account_done
import dev.vladleesi.braindanceapp.resources.account_email_added
import dev.vladleesi.braindanceapp.resources.account_link_apple
import dev.vladleesi.braindanceapp.resources.account_link_google
import dev.vladleesi.braindanceapp.resources.account_load_failed
import dev.vladleesi.braindanceapp.resources.account_method_apple
import dev.vladleesi.braindanceapp.resources.account_method_email
import dev.vladleesi.braindanceapp.resources.account_method_email_no_password
import dev.vladleesi.braindanceapp.resources.account_method_google
import dev.vladleesi.braindanceapp.resources.account_method_other
import dev.vladleesi.braindanceapp.resources.account_methods
import dev.vladleesi.braindanceapp.resources.account_passkeys
import dev.vladleesi.braindanceapp.resources.account_password_change
import dev.vladleesi.braindanceapp.resources.account_password_remove
import dev.vladleesi.braindanceapp.resources.account_password_saved
import dev.vladleesi.braindanceapp.resources.account_password_set
import dev.vladleesi.braindanceapp.resources.account_recovery_codes
import dev.vladleesi.braindanceapp.resources.account_recovery_intro
import dev.vladleesi.braindanceapp.resources.account_recovery_left
import dev.vladleesi.braindanceapp.resources.account_recovery_new
import dev.vladleesi.braindanceapp.resources.account_remove
import dev.vladleesi.braindanceapp.resources.account_save
import dev.vladleesi.braindanceapp.resources.account_security
import dev.vladleesi.braindanceapp.resources.account_sign_in_again
import dev.vladleesi.braindanceapp.resources.account_sign_out
import dev.vladleesi.braindanceapp.resources.account_sign_out_device
import dev.vladleesi.braindanceapp.resources.account_sign_out_everywhere
import dev.vladleesi.braindanceapp.resources.account_step_up_app
import dev.vladleesi.braindanceapp.resources.account_step_up_recent
import dev.vladleesi.braindanceapp.resources.account_this_device
import dev.vladleesi.braindanceapp.resources.account_title
import dev.vladleesi.braindanceapp.resources.account_unknown_device
import dev.vladleesi.braindanceapp.resources.auth_code
import dev.vladleesi.braindanceapp.resources.auth_code_sent
import dev.vladleesi.braindanceapp.resources.auth_confirm
import dev.vladleesi.braindanceapp.resources.auth_email
import dev.vladleesi.braindanceapp.resources.auth_new_password
import dev.vladleesi.braindanceapp.resources.auth_password_rules
import dev.vladleesi.braindanceapp.resources.auth_recovery_code
import dev.vladleesi.braindanceapp.resources.auth_send_code
import dev.vladleesi.braindanceapp.resources.auth_try_again
import dev.vladleesi.braindanceapp.resources.auth_use_passkey
import dev.vladleesi.braindanceapp.resources.auth_use_recovery
import dev.vladleesi.braindanceapp.resources.auth_verify
import dev.vladleesi.braindanceapp.ui.auth.AuthBody
import dev.vladleesi.braindanceapp.ui.auth.AuthField
import dev.vladleesi.braindanceapp.ui.auth.AuthHeading
import dev.vladleesi.braindanceapp.ui.auth.AuthLink
import dev.vladleesi.braindanceapp.ui.auth.AuthPage
import dev.vladleesi.braindanceapp.ui.auth.AuthTextField
import dev.vladleesi.braindanceapp.ui.auth.NoticeText
import dev.vladleesi.braindanceapp.ui.auth.PlatformCredentials
import dev.vladleesi.braindanceapp.ui.auth.ProblemText
import dev.vladleesi.braindanceapp.ui.auth.rememberPlatformCredentials
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountLoad
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountNotice
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPanel
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountUiState
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import dev.vladleesi.braindanceapp.ui.style.text as textColor

@Composable
fun AccountScreen(
    onBackButtonPressed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = koinViewModel<AccountViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val credentials = rememberPlatformCredentials()
    LaunchedEffect(viewModel) { viewModel.load() }
    LaunchedEffect(state.signedOut) { if (state.signedOut) onBackButtonPressed() }
    PageTitle(AccountRoute, stringResource(Res.string.account_title))
    AccountContent(
        state = state,
        actions = remember(viewModel, credentials) { AccountActions(viewModel, credentials) },
        onBackButtonPressed = { if (state.panel != null) viewModel.dismissPanel() else onBackButtonPressed() },
        modifier = modifier,
    )
}

/** Binds the page to the ViewModel and the platform's credential pieces. */
internal class AccountActions(
    val viewModel: AccountViewModel?,
    val credentials: PlatformCredentials?,
) {
    val linkable: Set<NativeProvider> get() = credentials?.nativeProviders.orEmpty()
    val passkeys: Boolean get() = credentials?.supportsPasskeys == true

    fun link(provider: NativeProvider) {
        val credentials = credentials ?: return
        viewModel?.link(provider) { nonce -> credentials.credential(provider, nonce) }
    }

    fun addPasskey() {
        val credentials = credentials ?: return
        viewModel?.addPasskey(credentials::createPasskey)
    }

    fun stepUpWithPasskey() {
        val credentials = credentials ?: return
        viewModel?.stepUpWithPasskey(credentials::getPasskey)
    }
}

@Composable
internal fun AccountContent(
    state: AccountUiState,
    actions: AccountActions,
    onBackButtonPressed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = actions.viewModel
    AuthPage(stringResource(Res.string.account_title), onBackButtonPressed, modifier) {
        val panel = state.panel
        val load = state.load
        when {
            panel != null -> Panel(panel, state, actions)
            load is AccountLoad.Loading -> AuthBody("…")
            load is AccountLoad.Failed -> {
                AuthBody(stringResource(Res.string.account_load_failed))
                ProblemText(load.problem)
                PrimaryButton(stringResource(Res.string.auth_try_again), { viewModel?.load() })
            }
            load is AccountLoad.Loaded -> {
                when (state.notice) {
                    AccountNotice.PasswordSaved -> NoticeText(stringResource(Res.string.account_password_saved))
                    AccountNotice.EmailAdded -> NoticeText(stringResource(Res.string.account_email_added))
                    null -> Unit
                }
                ProblemText(state.problem)
                MethodsSection(load.account, state.busy, actions)
                SecuritySection(load.account, load.passkeys, state.busy, actions)
                DevicesSection(load.sessions, state.busy, actions)
                Section(title = null) {
                    AuthLink(
                        stringResource(Res.string.account_sign_out),
                        { viewModel?.signOut() },
                        enabled = !state.busy,
                    )
                    AuthLink(
                        stringResource(Res.string.account_sign_out_everywhere),
                        { viewModel?.signOutEverywhere() },
                        enabled = !state.busy,
                    )
                    AuthLink(
                        stringResource(Res.string.account_delete),
                        { viewModel?.showPanel(AccountPanel.ConfirmDelete) },
                        enabled = !state.busy,
                    )
                }
            }
        }
    }
}

@Composable
private fun Section(
    title: String?,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(surface, CornerShapes.large)
                .padding(Dimens.space5),
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        if (title != null) {
            Text(text = title, style = productType.h3, color = textColor, modifier = Modifier.semantics { heading() })
        }
        content()
    }
}

/** A setting: its name, its state or detail under it, and an action at the end. */
@Composable
private fun SettingRow(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space1)) {
            Text(text = title, style = productType.body, color = textColor)
            if (!detail.isNullOrBlank()) Text(text = detail, style = productType.meta, color = textMuted)
        }
        trailing()
    }
}

@Composable
private fun MethodsSection(
    account: Account,
    busy: Boolean,
    actions: AccountActions,
) {
    val viewModel = actions.viewModel
    Section(stringResource(Res.string.account_methods)) {
        account.identities.forEach { identity ->
            key(identity.id) {
                SettingRow(
                    title = stringResource(identity.label(account.hasPassword)),
                    detail = identity.email,
                ) {
                    AuthLink(
                        stringResource(Res.string.account_remove),
                        { viewModel?.unlink(identity.id) },
                        enabled = !busy,
                    )
                }
            }
        }
        val linked = account.identities.map { it.provider }.toSet()
        actions.linkable.filter { it.identityProvider() !in linked }.forEach { provider ->
            AuthLink(stringResource(provider.linkLabel()), { actions.link(provider) }, enabled = !busy)
        }
        if (IdentityProvider.Email !in linked) {
            AuthLink(
                stringResource(Res.string.account_add_email),
                { viewModel?.showPanel(AccountPanel.AddEmail(codeSentTo = null)) },
                enabled = !busy,
            )
        } else {
            AuthLink(
                stringResource(
                    if (account.hasPassword) Res.string.account_password_change else Res.string.account_password_set,
                ),
                { viewModel?.showPanel(AccountPanel.SetPassword(changing = account.hasPassword)) },
                enabled = !busy,
            )
            if (account.hasPassword) {
                AuthLink(
                    stringResource(Res.string.account_password_remove),
                    { viewModel?.removePassword() },
                    enabled = !busy,
                )
            }
        }
    }
}

@Composable
private fun SecuritySection(
    account: Account,
    passkeys: List<Passkey>,
    busy: Boolean,
    actions: AccountActions,
) {
    val viewModel = actions.viewModel
    Section(stringResource(Res.string.account_security)) {
        SettingRow(
            title = stringResource(Res.string.account_authenticator),
            detail =
                stringResource(
                    if (account.authenticatorApp) {
                        Res.string.account_authenticator_on
                    } else {
                        Res.string.account_authenticator_off
                    },
                ),
        ) {
            if (account.authenticatorApp) {
                AuthLink(stringResource(Res.string.account_authenticator_turn_off), {
                    viewModel?.turnOffAuthenticator()
                }, enabled = !busy)
            } else {
                AuthLink(stringResource(Res.string.account_authenticator_setup), {
                    viewModel?.startAuthenticatorSetup()
                }, enabled = !busy)
            }
        }
        if (account.authenticatorApp) {
            SettingRow(
                title = stringResource(Res.string.account_recovery_codes),
                detail = stringResource(Res.string.account_recovery_left, account.recoveryCodesLeft),
            ) {
                AuthLink(
                    stringResource(Res.string.account_recovery_new),
                    { viewModel?.newRecoveryCodes() },
                    enabled = !busy,
                )
            }
        }
        Text(text = stringResource(Res.string.account_passkeys), style = productType.body, color = textColor)
        passkeys.forEach { passkey ->
            key(passkey.id) {
                SettingRow(title = passkey.name, detail = null) {
                    AuthLink(
                        stringResource(Res.string.account_remove),
                        { viewModel?.removePasskey(passkey.id) },
                        enabled = !busy,
                    )
                }
            }
        }
        if (actions.passkeys) {
            AuthLink(stringResource(Res.string.account_add_passkey), actions::addPasskey, enabled = !busy)
        }
    }
}

@Composable
private fun DevicesSection(
    sessions: List<DeviceSession>,
    busy: Boolean,
    actions: AccountActions,
) {
    Section(stringResource(Res.string.account_devices)) {
        sessions.sortedByDescending { it.current }.forEach { session ->
            key(session.id) {
                SettingRow(
                    title =
                        session.deviceName ?: stringResource(Res.string.account_unknown_device),
                    detail = null,
                ) {
                    if (session.current) {
                        Tag(text = stringResource(Res.string.account_this_device))
                    } else {
                        AuthLink(
                            stringResource(Res.string.account_sign_out_device),
                            { actions.viewModel?.revokeSession(session.id) },
                            enabled = !busy,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Panel(
    panel: AccountPanel,
    state: AccountUiState,
    actions: AccountActions,
) {
    val viewModel = actions.viewModel
    when (panel) {
        is AccountPanel.AuthenticatorSetup -> AuthenticatorSetupPanel(panel, state, actions)
        is AccountPanel.RecoveryCodes -> RecoveryCodesPanel(panel.codes) { viewModel?.dismissPanel() }
        is AccountPanel.SetPassword -> SetPasswordPanel(panel, state, actions)
        is AccountPanel.AddEmail -> AddEmailPanel(panel, state, actions)
        AccountPanel.ConfirmDelete -> {
            AuthHeading(stringResource(Res.string.account_delete))
            AuthBody(stringResource(Res.string.account_delete_confirm))
            ProblemText(state.problem)
            PrimaryButton(
                text = stringResource(Res.string.account_delete_button),
                onClick = { viewModel?.deleteAccount() },
                loading = state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is AccountPanel.StepUp -> StepUpPanel(panel, state, actions)
    }
    if (panel !is AccountPanel.RecoveryCodes) {
        AuthLink(stringResource(Res.string.account_cancel), { viewModel?.dismissPanel() }, enabled = !state.busy)
    }
}

@Composable
private fun AuthenticatorSetupPanel(
    panel: AccountPanel.AuthenticatorSetup,
    state: AccountUiState,
    actions: AccountActions,
) {
    var code by rememberSaveable { mutableStateOf("") }
    AuthHeading(stringResource(Res.string.account_authenticator))
    AuthBody(stringResource(Res.string.account_authenticator_setup_intro))
    CopyableValue(
        label = stringResource(Res.string.account_authenticator_key),
        value = panel.secret.chunked(KEY_GROUP).joinToString(" "),
    )
    CodeInput(code, { code = it }, state.busy) { actions.viewModel?.confirmAuthenticator(code) }
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.auth_verify),
        onClick = { actions.viewModel?.confirmAuthenticator(code) },
        enabled = code.length == CODE_DIGITS,
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun RecoveryCodesPanel(
    codes: List<String>,
    onDone: () -> Unit,
) {
    AuthHeading(stringResource(Res.string.account_recovery_codes))
    AuthBody(stringResource(Res.string.account_recovery_intro))
    CopyableValue(label = null, value = codes.joinToString("\n"))
    PrimaryButton(text = stringResource(Res.string.account_done), onClick = onDone, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun SetPasswordPanel(
    panel: AccountPanel.SetPassword,
    state: AccountUiState,
    actions: AccountActions,
) {
    var password by remember { mutableStateOf("") }
    AuthHeading(
        stringResource(if (panel.changing) Res.string.account_password_change else Res.string.account_password_set),
    )
    AuthTextField(
        value = password,
        onValueChange = { password = it },
        label = stringResource(Res.string.auth_new_password),
        kind = AuthField.NewPassword,
        imeAction = ImeAction.Done,
        onDone = { if (password.isNotEmpty()) actions.viewModel?.setPassword(password) },
        enabled = !state.busy,
    )
    AuthBody(stringResource(Res.string.auth_password_rules))
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.account_save),
        onClick = { actions.viewModel?.setPassword(password) },
        enabled = password.isNotEmpty(),
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun AddEmailPanel(
    panel: AccountPanel.AddEmail,
    state: AccountUiState,
    actions: AccountActions,
) {
    AuthHeading(stringResource(Res.string.account_add_email))
    val sentTo = panel.codeSentTo
    if (sentTo == null) {
        var email by rememberSaveable { mutableStateOf("") }
        AuthTextField(
            value = email,
            onValueChange = { email = it },
            label = stringResource(Res.string.auth_email),
            kind = AuthField.Email,
            imeAction = ImeAction.Done,
            onDone = { if (email.isNotBlank()) actions.viewModel?.addEmailStart(email) },
            enabled = !state.busy,
        )
        ProblemText(state.problem)
        PrimaryButton(
            text = stringResource(Res.string.auth_send_code),
            onClick = { actions.viewModel?.addEmailStart(email) },
            enabled = email.isNotBlank(),
            loading = state.busy,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        var code by rememberSaveable { mutableStateOf("") }
        AuthBody(stringResource(Res.string.auth_code_sent, sentTo))
        CodeInput(code, { code = it }, state.busy) { actions.viewModel?.addEmailVerify(code) }
        ProblemText(state.problem)
        PrimaryButton(
            text = stringResource(Res.string.auth_confirm),
            onClick = { actions.viewModel?.addEmailVerify(code) },
            enabled = code.length == CODE_DIGITS,
            loading = state.busy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StepUpPanel(
    panel: AccountPanel.StepUp,
    state: AccountUiState,
    actions: AccountActions,
) {
    val viewModel = actions.viewModel
    var recovery by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable(recovery) { mutableStateOf("") }
    AuthHeading(stringResource(Res.string.account_confirm_identity))
    if (panel.withAuthenticator) {
        AuthBody(stringResource(Res.string.account_step_up_app))
        if (recovery) {
            AuthTextField(
                value = code,
                onValueChange = { code = it },
                label = stringResource(Res.string.auth_recovery_code),
                kind = AuthField.RecoveryCode,
                imeAction = ImeAction.Done,
                onDone = { viewModel?.stepUpWithRecoveryCode(code) },
                enabled = !state.busy,
            )
        } else {
            CodeInput(code, { code = it }, state.busy) { viewModel?.stepUpWithCode(code) }
        }
        ProblemText(state.problem)
        PrimaryButton(
            text = stringResource(Res.string.auth_verify),
            onClick = { if (recovery) viewModel?.stepUpWithRecoveryCode(code) else viewModel?.stepUpWithCode(code) },
            enabled = code.isNotBlank(),
            loading = state.busy,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!recovery) {
            AuthLink(
                stringResource(Res.string.auth_use_recovery),
                { recovery = true },
                enabled = !state.busy,
            )
        }
    } else {
        AuthBody(stringResource(Res.string.account_step_up_recent))
        ProblemText(state.problem)
        AuthLink(stringResource(Res.string.account_sign_in_again), { viewModel?.signOut() }, enabled = !state.busy)
    }
    if (actions.passkeys) {
        AuthLink(stringResource(Res.string.auth_use_passkey), actions::stepUpWithPasskey, enabled = !state.busy)
    }
}

@Composable
private fun CodeInput(
    code: String,
    onCodeChange: (String) -> Unit,
    busy: Boolean,
    onDone: () -> Unit,
) {
    AuthTextField(
        value = code,
        onValueChange = { onCodeChange(it.filter(Char::isDigit).take(CODE_DIGITS)) },
        label = stringResource(Res.string.auth_code),
        kind = AuthField.Code,
        imeAction = ImeAction.Done,
        onDone = { if (code.length == CODE_DIGITS) onDone() },
        enabled = !busy,
    )
}

/** A value to copy by hand or with the button, such as a setup key or recovery codes. */
@Composable
private fun CopyableValue(
    label: String?,
    value: String,
) {
    // Compose's common Clipboard API does not yet expose a plain-text ClipEntry factory (see Share.kt).
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember(value) { mutableStateOf(false) }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(surface, CornerShapes.small)
                .padding(Dimens.space4),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        if (label != null) Text(text = label, style = productType.label, color = textMuted)
        Text(text = value, style = productType.body, color = textColor)
        AuthLink(
            text = stringResource(if (copied) Res.string.account_copied else Res.string.account_copy),
            onClick = {
                clipboard.setText(AnnotatedString(value.replace(" ", "")))
                copied = true
            },
        )
    }
}

private fun LinkedIdentity.label(hasPassword: Boolean) =
    when (provider) {
        IdentityProvider.Google -> Res.string.account_method_google
        IdentityProvider.Apple -> Res.string.account_method_apple
        IdentityProvider.Email ->
            if (hasPassword) Res.string.account_method_email else Res.string.account_method_email_no_password
        IdentityProvider.Other -> Res.string.account_method_other
    }

private fun NativeProvider.identityProvider() =
    when (this) {
        NativeProvider.Google -> IdentityProvider.Google
        NativeProvider.Apple -> IdentityProvider.Apple
    }

private fun NativeProvider.linkLabel() =
    when (this) {
        NativeProvider.Google -> Res.string.account_link_google
        NativeProvider.Apple -> Res.string.account_link_apple
    }

private const val CODE_DIGITS = 6
private const val KEY_GROUP = 4

@Preview
@Composable
internal fun AccountContentPreview() {
    BraindanceTheme {
        AccountContent(
            state =
                AccountUiState(
                    load =
                        AccountLoad.Loaded(
                            account =
                                Account(
                                    id = "u",
                                    displayName = "Player",
                                    avatarUrl = null,
                                    identities =
                                        listOf(
                                            LinkedIdentity("1", IdentityProvider.Google, "player@example.com", false),
                                        ),
                                    authenticatorApp = true,
                                    recoveryCodesLeft = 8,
                                    passkeys = 1,
                                    hasPassword = false,
                                ),
                            sessions = listOf(DeviceSession("s", "Pixel 9", null, "google", null, current = true)),
                            passkeys = listOf(Passkey("p", "Phone", null, null)),
                        ),
                ),
            actions = AccountActions(viewModel = null, credentials = null),
            onBackButtonPressed = {},
        )
    }
}
