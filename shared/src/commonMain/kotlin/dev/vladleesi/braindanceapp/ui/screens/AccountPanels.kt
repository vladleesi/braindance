// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.Checkbox
import androidx.compose.material.CheckboxDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.account_add_email
import dev.vladleesi.braindanceapp.resources.account_authenticator
import dev.vladleesi.braindanceapp.resources.account_authenticator_key
import dev.vladleesi.braindanceapp.resources.account_authenticator_manual
import dev.vladleesi.braindanceapp.resources.account_authenticator_qr
import dev.vladleesi.braindanceapp.resources.account_authenticator_setup_intro
import dev.vladleesi.braindanceapp.resources.account_authenticator_show_qr
import dev.vladleesi.braindanceapp.resources.account_authenticator_step_code
import dev.vladleesi.braindanceapp.resources.account_authenticator_step_number
import dev.vladleesi.braindanceapp.resources.account_authenticator_step_scan
import dev.vladleesi.braindanceapp.resources.account_cancel
import dev.vladleesi.braindanceapp.resources.account_confirm_identity
import dev.vladleesi.braindanceapp.resources.account_copied
import dev.vladleesi.braindanceapp.resources.account_copy
import dev.vladleesi.braindanceapp.resources.account_delete
import dev.vladleesi.braindanceapp.resources.account_delete_button
import dev.vladleesi.braindanceapp.resources.account_delete_intro
import dev.vladleesi.braindanceapp.resources.account_delete_keep
import dev.vladleesi.braindanceapp.resources.account_delete_point_cancel
import dev.vladleesi.braindanceapp.resources.account_delete_point_erased
import dev.vladleesi.braindanceapp.resources.account_delete_point_final
import dev.vladleesi.braindanceapp.resources.account_delete_understand
import dev.vladleesi.braindanceapp.resources.account_done
import dev.vladleesi.braindanceapp.resources.account_password_change
import dev.vladleesi.braindanceapp.resources.account_password_intro
import dev.vladleesi.braindanceapp.resources.account_password_remove
import dev.vladleesi.braindanceapp.resources.account_password_set
import dev.vladleesi.braindanceapp.resources.account_recovery_codes
import dev.vladleesi.braindanceapp.resources.account_recovery_intro
import dev.vladleesi.braindanceapp.resources.account_recovery_new
import dev.vladleesi.braindanceapp.resources.account_recovery_new_intro
import dev.vladleesi.braindanceapp.resources.account_recovery_new_title
import dev.vladleesi.braindanceapp.resources.account_save
import dev.vladleesi.braindanceapp.resources.account_sign_in_again
import dev.vladleesi.braindanceapp.resources.account_step_up_app
import dev.vladleesi.braindanceapp.resources.account_step_up_recent
import dev.vladleesi.braindanceapp.resources.account_step_up_recent_no_passkey
import dev.vladleesi.braindanceapp.resources.auth_code_sent
import dev.vladleesi.braindanceapp.resources.auth_confirm
import dev.vladleesi.braindanceapp.resources.auth_email
import dev.vladleesi.braindanceapp.resources.auth_email_placeholder
import dev.vladleesi.braindanceapp.resources.auth_password
import dev.vladleesi.braindanceapp.resources.auth_password_rule_hint
import dev.vladleesi.braindanceapp.resources.auth_password_rule_length
import dev.vladleesi.braindanceapp.resources.auth_recovery_code
import dev.vladleesi.braindanceapp.resources.auth_send_code
import dev.vladleesi.braindanceapp.resources.auth_use_app
import dev.vladleesi.braindanceapp.resources.auth_use_passkey
import dev.vladleesi.braindanceapp.resources.auth_use_recovery
import dev.vladleesi.braindanceapp.resources.auth_verify
import dev.vladleesi.braindanceapp.ui.auth.AuthBody
import dev.vladleesi.braindanceapp.ui.auth.AuthField
import dev.vladleesi.braindanceapp.ui.auth.AuthLink
import dev.vladleesi.braindanceapp.ui.auth.AuthLinkGroup
import dev.vladleesi.braindanceapp.ui.auth.AuthTextField
import dev.vladleesi.braindanceapp.ui.auth.CODE_LENGTH
import dev.vladleesi.braindanceapp.ui.auth.CodeField
import dev.vladleesi.braindanceapp.ui.auth.PasswordRequirement
import dev.vladleesi.braindanceapp.ui.auth.ProblemText
import dev.vladleesi.braindanceapp.ui.auth.SupportNote
import dev.vladleesi.braindanceapp.ui.auth.withEmphasis
import dev.vladleesi.braindanceapp.ui.components.DangerButton
import dev.vladleesi.braindanceapp.ui.components.DisclosureButton
import dev.vladleesi.braindanceapp.ui.components.DisclosureLayout
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.QrCodeImage
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.onDanger
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountLoad
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPanel
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountUiState
import dev.vladleesi.braindanceapp.utils.QrCode
import dev.vladleesi.braindanceapp.utils.smoothResize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import dev.vladleesi.braindanceapp.ui.style.text as textColor

/** The page title of [panel]: each focused step names itself in the top bar, as the guide's Delete account does. */
internal fun AccountPanel.title(): StringResource =
    when (this) {
        is AccountPanel.AuthenticatorSetup -> Res.string.account_authenticator
        is AccountPanel.RecoveryCodes -> Res.string.account_recovery_codes
        AccountPanel.ConfirmNewRecoveryCodes -> Res.string.account_recovery_new_title
        is AccountPanel.SetPassword ->
            if (changing) Res.string.account_password_change else Res.string.account_password_set
        is AccountPanel.AddEmail -> Res.string.account_add_email
        AccountPanel.ConfirmDelete -> Res.string.account_delete
        is AccountPanel.StepUp -> Res.string.account_confirm_identity
    }

@Composable
internal fun Panel(
    panel: AccountPanel,
    accountLabel: String,
    state: AccountUiState,
    actions: AccountActions,
) {
    val viewModel = actions.viewModel
    when (panel) {
        is AccountPanel.AuthenticatorSetup -> AuthenticatorSetupPanel(panel, state, actions)
        is AccountPanel.RecoveryCodes -> RecoveryCodesPanel(panel.codes) { viewModel?.dismissPanel() }
        is AccountPanel.SetPassword -> SetPasswordPanel(panel, accountLabel, state, actions)
        is AccountPanel.AddEmail -> AddEmailPanel(panel, state, actions)
        AccountPanel.ConfirmNewRecoveryCodes -> ConfirmNewRecoveryCodesPanel(state, actions)
        AccountPanel.ConfirmDelete -> DeleteAccountPanel(accountLabel, state, actions)
        is AccountPanel.StepUp -> StepUpPanel(panel, state, actions)
    }
}

/**
 * Cancel for a focused step, in the step's [AuthLinkGroup] with its other links. Delete has its own "Keep my account"
 * and the codes are shown once and end with Done, so those two have none.
 */
@Composable
private fun CancelLink(
    state: AccountUiState,
    actions: AccountActions,
) {
    AuthLink(stringResource(Res.string.account_cancel), { actions.viewModel?.dismissPanel() }, enabled = !state.busy)
}

/** The step-up's line when the authenticator app is off: it names a passkey only when the passkey link shows. */
internal fun stepUpRecentText(offersPasskey: Boolean): StringResource =
    if (offersPasskey) Res.string.account_step_up_recent else Res.string.account_step_up_recent_no_passkey

/**
 * Whether the step-up offers a passkey: the platform can use one, and the account is not known to have none. While the
 * account is not loaded the answer is unknown, so the link still shows and the backend decides.
 */
internal fun offersStepUpPasskey(
    platformSupportsPasskeys: Boolean,
    load: AccountLoad,
): Boolean = platformSupportsPasskeys && (load as? AccountLoad.Loaded)?.account?.passkeys != 0

@Composable
private fun AuthenticatorSetupPanel(
    panel: AccountPanel.AuthenticatorSetup,
    state: AccountUiState,
    actions: AccountActions,
) {
    val code = remember { TextFieldState() }
    val submit = { if (code.text.length == CODE_LENGTH) actions.viewModel?.confirmAuthenticator(code.text.toString()) }
    // Only an authenticator link becomes a code: whatever else the API sent is not something to scan.
    val qr =
        remember(panel.otpauthUri) {
            panel.otpauthUri.startsWith(OTPAUTH_SCHEME) &&
                QrCode.encodeOrNull(panel.otpauthUri) != null
        }
    val key = panel.secret.chunked(KEY_GROUP).joinToString(" ")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= SideBySideMinWidth) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.width(QrColumnWidth), verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
                    if (qr) {
                        QrCodeImage(
                            content = panel.otpauthUri,
                            description = stringResource(Res.string.account_authenticator_qr),
                        )
                    }
                    KeyDisclosure(key, startOpen = !qr)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                    if (qr) Step(1, stringResource(Res.string.account_authenticator_step_scan))
                    Step(if (qr) 2 else 1, stringResource(Res.string.account_authenticator_step_code))
                    VerifyCode(code, state, submit)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4), modifier = Modifier.fillMaxWidth()) {
                AuthBody(stringResource(Res.string.account_authenticator_setup_intro))
                // No "open in app" link: a custom scheme such as otpauth:// can be claimed by any installed app, which
                // would then receive the secret. The key is copied by hand instead.
                CopyableValue(label = stringResource(Res.string.account_authenticator_key), value = key)
                // Scanning a code shown on the same phone is impossible, so the code is there for another device.
                if (qr) QrDisclosure(panel.otpauthUri)
                VerifyCode(code, state, submit)
            }
        }
    }
    AuthLinkGroup { CancelLink(state, actions) }
}

/** The code field, its problem, and the one main action, shared by both layouts. */
@Composable
private fun VerifyCode(
    code: TextFieldState,
    state: AccountUiState,
    submit: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4), modifier = Modifier.fillMaxWidth()) {
        CodeField(code, state.busy, state.problem != null, submit)
        ProblemText(state.problem)
        PrimaryButton(
            text = stringResource(Res.string.auth_verify),
            onClick = submit,
            enabled = code.text.length == CODE_LENGTH,
            loading = state.busy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A numbered instruction: a small numbered disc and a line of text, so a layout of two steps reads in order. */
@Composable
private fun Step(
    number: Int,
    text: String,
) {
    val label = stringResource(Res.string.account_authenticator_step_number, number)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.size(StepDiscSize).background(control, CircleShape).semantics {
                    contentDescription =
                        label
                },
        ) {
            Text(text = number.toString(), style = productType.label, color = textColor)
        }
        Text(text = text, style = productType.body, color = textColor)
    }
}

/**
 * The manual key behind a disclosure: the accessible alternative to the code, one tap away rather than gone. It starts
 * open when there is no code to scan.
 */
@Composable
private fun KeyDisclosure(
    key: String,
    startOpen: Boolean,
) {
    // Not saved with the screen's state: the key is a secret.
    var open by remember { mutableStateOf(startOpen) }
    Column(Modifier.fillMaxWidth().smoothResize()) {
        if (!startOpen) {
            DisclosureButton(
                label = stringResource(Res.string.account_authenticator_manual),
                expanded = open,
                onClick = { open = !open },
                layout = DisclosureLayout.Inline,
            )
        }
        if (open) CopyableValue(label = stringResource(Res.string.account_authenticator_key), value = key)
    }
}

@Composable
private fun QrDisclosure(otpauthUri: String) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().smoothResize(), verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        DisclosureButton(
            label = stringResource(Res.string.account_authenticator_show_qr),
            expanded = open,
            onClick = { open = !open },
            layout = DisclosureLayout.Inline,
        )
        if (open) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QrCodeImage(content = otpauthUri, description = stringResource(Res.string.account_authenticator_qr))
            }
        }
    }
}

/** The recovery codes in the card, in two columns when the width allows, with one copy for all of them. */
@Composable
private fun RecoveryCodesPanel(
    codes: List<String>,
    onDone: () -> Unit,
) {
    AuthBody(stringResource(Res.string.account_recovery_intro))
    CopyableValue(label = null, value = codes.joinToString("\n"), items = codes)
    PrimaryButton(text = stringResource(Res.string.account_done), onClick = onDone, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun SetPasswordPanel(
    panel: AccountPanel.SetPassword,
    accountLabel: String,
    state: AccountUiState,
    actions: AccountActions,
) {
    val password = remember { TextFieldState() }
    val submit = { if (password.text.isNotEmpty()) actions.viewModel?.setPassword(password.text.toString()) }
    AuthBody(stringResource(Res.string.account_password_intro, accountLabel))
    AuthTextField(
        state = password,
        label = stringResource(Res.string.auth_password),
        kind = AuthField.NewPassword,
        imeAction = ImeAction.Done,
        onDone = submit,
        enabled = !state.busy,
        invalid = state.problem != null,
        autofocus = true,
    )
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space1), modifier = Modifier.fillMaxWidth()) {
        PasswordRequirement(
            stringResource(Res.string.auth_password_rule_length),
            met =
                password.text.length >= MIN_PASSWORD,
        )
        Text(
            text = stringResource(Res.string.auth_password_rule_hint),
            style = productType.label,
            color = textMuted,
            modifier = Modifier.padding(start = Dimens.space6),
        )
    }
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.account_save),
        onClick = submit,
        enabled = password.text.isNotEmpty(),
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
    AuthLinkGroup {
        if (panel.changing) {
            AuthLink(
                text = stringResource(Res.string.account_password_remove),
                onClick = { actions.viewModel?.removePassword() },
                enabled = !state.busy,
                danger = true,
            )
        }
        CancelLink(state, actions)
    }
}

@Composable
private fun AddEmailPanel(
    panel: AccountPanel.AddEmail,
    state: AccountUiState,
    actions: AccountActions,
) {
    val sentTo = panel.codeSentTo
    if (sentTo == null) {
        val email = remember { TextFieldState() }
        val submit = { if (email.text.isNotBlank()) actions.viewModel?.addEmailStart(email.text.toString()) }
        AuthTextField(
            state = email,
            label = stringResource(Res.string.auth_email),
            kind = AuthField.Email,
            placeholder = stringResource(Res.string.auth_email_placeholder),
            imeAction = ImeAction.Done,
            onDone = submit,
            enabled = !state.busy,
            invalid = state.problem != null,
        )
        ProblemText(state.problem)
        PrimaryButton(
            text = stringResource(Res.string.auth_send_code),
            onClick = submit,
            enabled = email.text.isNotBlank(),
            loading = state.busy,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        val code = remember { TextFieldState() }
        val submit = { if (code.text.length == CODE_LENGTH) actions.viewModel?.addEmailVerify(code.text.toString()) }
        AuthBody(withEmphasis(Res.string.auth_code_sent, sentTo))
        CodeField(code, state.busy, state.problem != null, submit)
        ProblemText(state.problem)
        PrimaryButton(
            text = stringResource(Res.string.auth_confirm),
            onClick = submit,
            enabled = code.text.length == CODE_LENGTH,
            loading = state.busy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    AuthLinkGroup { CancelLink(state, actions) }
}

/** Asks before new recovery codes replace the current ones. Only Get new codes sends the request. */
@Composable
private fun ConfirmNewRecoveryCodesPanel(
    state: AccountUiState,
    actions: AccountActions,
) {
    AuthBody(stringResource(Res.string.account_recovery_new_intro))
    ProblemText(state.problem)
    PrimaryButton(
        text = stringResource(Res.string.account_recovery_new),
        onClick = { actions.viewModel?.newRecoveryCodes() },
        loading = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
    AuthLinkGroup { CancelLink(state, actions) }
}

@Composable
private fun StepUpPanel(
    panel: AccountPanel.StepUp,
    state: AccountUiState,
    actions: AccountActions,
) {
    val viewModel = actions.viewModel
    var recovery by remember { mutableStateOf(false) }
    val code = remember(recovery) { TextFieldState() }
    val offersPasskey = offersStepUpPasskey(actions.passkeys, state.load)
    if (panel.withAuthenticator) {
        val submit = {
            val entered = code.text.toString()
            if (recovery) viewModel?.stepUpWithRecoveryCode(entered) else viewModel?.stepUpWithCode(entered)
        }
        // A passkey that failed is not the fault of the code field.
        val codeInvalid = state.problem != null && state.problem != AuthProblem.PasskeyRejected
        val ready = if (recovery) code.text.isNotBlank() else code.text.length == CODE_LENGTH
        AuthBody(stringResource(Res.string.account_step_up_app))
        if (recovery) {
            AuthTextField(
                state = code,
                label = stringResource(Res.string.auth_recovery_code),
                kind = AuthField.RecoveryCode,
                imeAction = ImeAction.Done,
                onDone = { if (ready) submit() },
                enabled = !state.busy,
                invalid = codeInvalid,
            )
        } else {
            CodeField(code, state.busy, codeInvalid) {
                if (ready) submit()
            }
        }
        ProblemText(state.problem)
        PrimaryButton(
            text = stringResource(Res.string.auth_verify),
            onClick = { submit() },
            enabled = ready,
            loading = state.busy,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        AuthBody(stringResource(stepUpRecentText(offersPasskey)))
        ProblemText(state.problem)
    }
    AuthLinkGroup {
        if (panel.withAuthenticator) {
            if (recovery) {
                AuthLink(stringResource(Res.string.auth_use_app), { recovery = false }, enabled = !state.busy)
            } else {
                AuthLink(stringResource(Res.string.auth_use_recovery), { recovery = true }, enabled = !state.busy)
            }
        }
        if (offersPasskey) {
            AuthLink(stringResource(Res.string.auth_use_passkey), actions::stepUpWithPasskey, enabled = !state.busy)
        }
        if (!panel.withAuthenticator) {
            AuthLink(stringResource(Res.string.account_sign_in_again), { viewModel?.signOut() }, enabled = !state.busy)
        }
        CancelLink(state, actions)
    }
    // Only an authenticator step-up can leave someone with no way through. Signing in again always has one.
    if (panel.withAuthenticator) SupportNote(actions.emailSupport)
}

/**
 * The last step before an account is erased: what happens, a box to tick, and a danger button that stays off until it
 * is ticked. "Keep my account" is the way out and sits beside it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeleteAccountPanel(
    accountLabel: String,
    state: AccountUiState,
    actions: AccountActions,
) {
    var understood by remember { mutableStateOf(false) }
    AuthBody(withEmphasis(Res.string.account_delete_intro, accountLabel))
    Column(
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
        modifier = Modifier.fillMaxWidth().background(surface, CornerShapes.row).padding(Dimens.space4),
    ) {
        listOf(
            Res.string.account_delete_point_erased,
            Res.string.account_delete_point_cancel,
            Res.string.account_delete_point_final,
        ).forEach { point ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space3)) {
                Text(text = "•", style = productType.body, color = textMuted)
                Text(text = stringResource(point), style = productType.body, color = textMuted)
            }
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = understood, enabled = !state.busy, role = Role.Checkbox) { understood = it },
    ) {
        Checkbox(
            checked = understood,
            onCheckedChange = null,
            enabled = !state.busy,
            colors =
                CheckboxDefaults.colors(
                    checkedColor = danger,
                    checkmarkColor = onDanger,
                    uncheckedColor = textMuted,
                ),
        )
        Text(text = stringResource(Res.string.account_delete_understand), style = productType.label, color = textColor)
    }
    ProblemText(state.problem)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
        modifier = Modifier.fillMaxWidth(),
    ) {
        DangerButton(
            text = stringResource(Res.string.account_delete_button),
            onClick = { actions.viewModel?.deleteAccount() },
            enabled = understood,
            loading = state.busy,
        )
        TonalButton(onClick = { actions.viewModel?.dismissPanel() }, enabled = !state.busy) {
            Text(text = stringResource(Res.string.account_delete_keep), style = productType.label)
        }
    }
}

/**
 * A value to copy by hand or with the button, such as a setup key or recovery codes. Pass [items] to show the value
 * as a list of codes, two to a row when the card is wide enough, while Copy still copies [value] whole.
 */
@Composable
private fun CopyableValue(
    label: String?,
    value: String,
    items: List<String>? = null,
) {
    // Compose's common Clipboard API does not yet expose a plain-text ClipEntry factory (see Share.kt).
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember(value) { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth().background(surface, CornerShapes.row).padding(Dimens.space4),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        if (label != null) Text(text = label, style = productType.label, color = textMuted)
        if (items == null) {
            Text(text = value, style = productType.body, color = textColor)
        } else {
            CodeGrid(items)
        }
        // The same pill as the other row actions, so Copy looks like something to press.
        RowAction(
            text = stringResource(if (copied) Res.string.account_copied else Res.string.account_copy),
            onClick = {
                clipboard.setText(AnnotatedString(value.replace(" ", "")))
                copied = true
            },
            enabled = true,
        )
    }
}

/**
 * Codes in rows of two when two of the widest fit side by side at the current font size and width, otherwise one to a
 * row. It measures the text instead of guessing a width, so a larger font scale never wraps a code in the middle.
 */
@Composable
private fun CodeGrid(items: List<String>) {
    val measurer = rememberTextMeasurer()
    val style = productType.body
    val widest = remember(items, style) { items.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0 }
    val gap = Dimens.space4
    val gapPx = with(LocalDensity.current) { gap.roundToPx() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (constraints.maxWidth >= widest * 2 + gapPx) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
            items.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { item ->
                        Text(
                            text = item,
                            style = style,
                            color = textColor,
                            softWrap = false,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private const val KEY_GROUP = 4

/** The QR code's column beside its steps: as wide as the widest code, so a dense link never overflows it. */
private val QrColumnWidth = 320.dp
private val StepDiscSize = 28.dp

/** Wide enough for the code beside its steps: the QR column, the gap, and a right column that still fits a field. */
private val SideBySideMinWidth = QrColumnWidth + Dimens.space8 + 288.dp
private const val OTPAUTH_SCHEME = "otpauth://"

/** The backend's minimum, for the live check; it counts after normalizing and is the one that decides. */
private const val MIN_PASSWORD = 15
