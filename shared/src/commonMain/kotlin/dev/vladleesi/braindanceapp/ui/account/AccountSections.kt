// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.account_active_now
import dev.vladleesi.braindanceapp.resources.account_add
import dev.vladleesi.braindanceapp.resources.account_add_email
import dev.vladleesi.braindanceapp.resources.account_add_passkey
import dev.vladleesi.braindanceapp.resources.account_authenticator
import dev.vladleesi.braindanceapp.resources.account_authenticator_off_detail
import dev.vladleesi.braindanceapp.resources.account_authenticator_on_detail
import dev.vladleesi.braindanceapp.resources.account_authenticator_setup
import dev.vladleesi.braindanceapp.resources.account_authenticator_turn_off
import dev.vladleesi.braindanceapp.resources.account_connect
import dev.vladleesi.braindanceapp.resources.account_connected
import dev.vladleesi.braindanceapp.resources.account_delete
import dev.vladleesi.braindanceapp.resources.account_delete_action
import dev.vladleesi.braindanceapp.resources.account_delete_detail
import dev.vladleesi.braindanceapp.resources.account_devices
import dev.vladleesi.braindanceapp.resources.account_email_not_added
import dev.vladleesi.braindanceapp.resources.account_last_active
import dev.vladleesi.braindanceapp.resources.account_method_apple
import dev.vladleesi.braindanceapp.resources.account_method_email
import dev.vladleesi.braindanceapp.resources.account_method_email_no_password
import dev.vladleesi.braindanceapp.resources.account_method_google
import dev.vladleesi.braindanceapp.resources.account_methods
import dev.vladleesi.braindanceapp.resources.account_not_connected
import dev.vladleesi.braindanceapp.resources.account_passkey_added
import dev.vladleesi.braindanceapp.resources.account_passkey_device_only
import dev.vladleesi.braindanceapp.resources.account_passkey_last_used
import dev.vladleesi.braindanceapp.resources.account_passkey_never_used
import dev.vladleesi.braindanceapp.resources.account_passkey_opening
import dev.vladleesi.braindanceapp.resources.account_passkey_saving
import dev.vladleesi.braindanceapp.resources.account_passkey_security_key
import dev.vladleesi.braindanceapp.resources.account_passkey_synced
import dev.vladleesi.braindanceapp.resources.account_passkey_this_device
import dev.vladleesi.braindanceapp.resources.account_passkeys
import dev.vladleesi.braindanceapp.resources.account_passkeys_none
import dev.vladleesi.braindanceapp.resources.account_passkeys_unread
import dev.vladleesi.braindanceapp.resources.account_passkeys_unsupported
import dev.vladleesi.braindanceapp.resources.account_password_change
import dev.vladleesi.braindanceapp.resources.account_password_set
import dev.vladleesi.braindanceapp.resources.account_recovery_codes
import dev.vladleesi.braindanceapp.resources.account_recovery_left
import dev.vladleesi.braindanceapp.resources.account_recovery_new
import dev.vladleesi.braindanceapp.resources.account_remove
import dev.vladleesi.braindanceapp.resources.account_remove_named
import dev.vladleesi.braindanceapp.resources.account_sign_out_device
import dev.vladleesi.braindanceapp.resources.account_sign_out_device_named
import dev.vladleesi.braindanceapp.resources.account_sign_out_everywhere
import dev.vladleesi.braindanceapp.resources.account_this_device
import dev.vladleesi.braindanceapp.resources.account_two_step
import dev.vladleesi.braindanceapp.resources.account_unknown_device
import dev.vladleesi.braindanceapp.resources.auth_try_again
import dev.vladleesi.braindanceapp.ui.auth.AuthLink
import dev.vladleesi.braindanceapp.ui.components.ButtonProgress
import dev.vladleesi.braindanceapp.ui.components.ButtonSize
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.formatShortDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import dev.vladleesi.braindanceapp.ui.style.text as textColor

private val RowMinHeight = 76.dp

/** A titled card of rows with a hairline between them. */
@Composable
internal fun SettingsSection(
    title: String,
    rows: List<@Composable () -> Unit>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3), modifier = Modifier.fillMaxWidth()) {
        Text(text = title, style = productType.h3, color = textColor, modifier = Modifier.semantics { heading() })
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(
                        surface,
                        CornerShapes.large,
                    ).padding(horizontal = Dimens.space5),
        ) {
            rows.forEachIndexed { index, row ->
                key(index) {
                    if (index > 0) Box(Modifier.fillMaxWidth().height(Dimens.one).background(divider))
                    row()
                }
            }
        }
    }
}

/** A setting: its name, its state under it, and an action at the end. Every row of every card is as tall. */
@Composable
internal fun SettingRow(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    /** The row's text is announced politely when it changes, such as a waiting state that appears under the title. */
    announce: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(
                    min = RowMinHeight,
                ).padding(vertical = Dimens.space3 + Dimens.micro),
    ) {
        Column(
            modifier =
                Modifier.weight(1f).then(
                    if (announce) {
                        Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        }
                    } else {
                        Modifier
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(Dimens.micro),
        ) {
            Text(text = title, style = productType.label.copy(fontWeight = FontWeight.SemiBold), color = textColor)
            if (!detail.isNullOrBlank()) Text(text = detail, style = productType.meta, color = textMuted)
        }
        trailing()
    }
}

/**
 * The pill at the end of a row. [destructive] colors the label for an action that removes something.
 * [contentDescription] names the pill's item for screen readers, such as Remove Pixel 8, while the pill shows the short
 * word, and replaces the word so that a screen reader reads one thing.
 */
@Composable
internal fun RowAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    destructive: Boolean = false,
    contentDescription: String? = null,
) {
    TonalButton(onClick = onClick, enabled = enabled, size = ButtonSize.Compact) {
        Text(
            text = text,
            style = productType.label.copy(fontWeight = FontWeight.SemiBold),
            color = if (destructive && enabled) danger else textColor,
            modifier =
                if (contentDescription == null) {
                    Modifier
                } else {
                    Modifier.clearAndSetSemantics { this.contentDescription = contentDescription }
                },
        )
    }
}

/** The sign-in methods the rows list, each with its action. Only the words and the calls live here. */
@Composable
internal fun MethodsSection(
    methods: List<AccountMethodRow>,
    busy: Boolean,
    actions: AccountActions,
) {
    val rows =
        methods.map { row ->
            val content: @Composable () -> Unit = { MethodSettingRow(row, busy, actions) }
            content
        }
    SettingsSection(stringResource(Res.string.account_methods), rows)
}

@Composable
private fun MethodSettingRow(
    row: AccountMethodRow,
    busy: Boolean,
    actions: AccountActions,
) {
    SettingRow(title = stringResource(row.title.label()), detail = row.detailText()) {
        RowAction(
            text = stringResource(row.action.label()),
            onClick = { actions.perform(row) },
            enabled = !busy,
            destructive = row.action == AccountMethodRow.Action.Remove,
        )
    }
}

private fun AccountMethodRow.Title.label(): StringResource =
    when (this) {
        AccountMethodRow.Title.EmailAndPassword -> Res.string.account_method_email
        AccountMethodRow.Title.EmailNoPassword -> Res.string.account_method_email_no_password
        AccountMethodRow.Title.Google -> Res.string.account_method_google
        AccountMethodRow.Title.Apple -> Res.string.account_method_apple
    }

@Composable
private fun AccountMethodRow.detailText(): String? =
    when (detail) {
        AccountMethodRow.Detail.Address -> address
        AccountMethodRow.Detail.Connected -> stringResource(Res.string.account_connected)
        AccountMethodRow.Detail.NotConnected -> stringResource(Res.string.account_not_connected)
        AccountMethodRow.Detail.NotAdded -> stringResource(Res.string.account_email_not_added)
    }

private fun AccountMethodRow.Action.label(): StringResource =
    when (this) {
        AccountMethodRow.Action.AddEmail -> Res.string.account_add_email
        AccountMethodRow.Action.SetPassword -> Res.string.account_password_set
        AccountMethodRow.Action.ChangePassword -> Res.string.account_password_change
        AccountMethodRow.Action.Connect -> Res.string.account_connect
        AccountMethodRow.Action.Remove -> Res.string.account_remove
    }

private fun AccountActions.perform(row: AccountMethodRow) {
    when (row.action) {
        AccountMethodRow.Action.AddEmail -> viewModel?.showPanel(AccountPanel.AddEmail(codeSentTo = null))
        AccountMethodRow.Action.SetPassword -> viewModel?.showPanel(AccountPanel.SetPassword(changing = false))
        AccountMethodRow.Action.ChangePassword -> viewModel?.showPanel(AccountPanel.SetPassword(changing = true))
        AccountMethodRow.Action.Connect -> row.method.provider?.let(::link)
        AccountMethodRow.Action.Remove -> row.identityId?.let { viewModel?.unlink(it) }
    }
}

@Composable
private fun SecuritySettingRow(
    row: AccountSecurityRow,
    busy: Boolean,
    actions: AccountActions,
) {
    val viewModel = actions.viewModel
    val authenticator = row.kind == AccountSecurityRow.Kind.Authenticator
    val authenticatorDetail =
        if (row.on) Res.string.account_authenticator_on_detail else Res.string.account_authenticator_off_detail
    SettingRow(
        title =
            stringResource(
                if (authenticator) Res.string.account_authenticator else Res.string.account_recovery_codes,
            ),
        detail =
            if (authenticator) {
                stringResource(authenticatorDetail)
            } else {
                stringResource(Res.string.account_recovery_left, row.recoveryCodesLeft ?: 0)
            },
    ) {
        RowAction(
            text = stringResource(row.action.label()),
            onClick = {
                when (row.action) {
                    AccountSecurityRow.Action.SetUp -> viewModel?.startAuthenticatorSetup()
                    AccountSecurityRow.Action.TurnOff -> viewModel?.turnOffAuthenticator()
                    AccountSecurityRow.Action.NewCodes -> viewModel?.showPanel(AccountPanel.ConfirmNewRecoveryCodes)
                }
            },
            enabled = !busy,
            destructive = row.action == AccountSecurityRow.Action.TurnOff,
        )
    }
}

private fun AccountSecurityRow.Action.label(): StringResource =
    when (this) {
        AccountSecurityRow.Action.SetUp -> Res.string.account_authenticator_setup
        AccountSecurityRow.Action.TurnOff -> Res.string.account_authenticator_turn_off
        AccountSecurityRow.Action.NewCodes -> Res.string.account_recovery_new
    }

/**
 * The two-step card: the authenticator app and, while it is on, its recovery codes, then the passkeys, one row each:
 * its name (the device it was made on, unless renamed), what kind it is, when it was added and last used, and Remove.
 * Adding one is the last row. With none yet it is the card's Passkeys line, with "None yet" under it.
 */
@Composable
internal fun TwoStepSection(
    security: List<AccountSecurityRow>,
    passkeys: AccountPasskeys,
    busy: Boolean,
    actions: AccountActions,
) {
    val viewModel = actions.viewModel
    val rows = mutableListOf<@Composable () -> Unit>()
    security.forEach { row -> rows += { SecuritySettingRow(row, busy, actions) } }
    if (passkeys.add == AccountPasskeys.Add.Unread) {
        rows +=
            {
                SettingRow(title = stringResource(Res.string.account_passkeys_unread), detail = null) {
                    RowAction(stringResource(Res.string.auth_try_again), { viewModel?.reload() }, !busy)
                }
            }
    }
    passkeys.rows.forEach { passkey ->
        rows +=
            {
                SettingRow(title = passkey.name, detail = passkey.description()) {
                    RowAction(
                        stringResource(Res.string.account_remove),
                        { viewModel?.removePasskey(passkey.id) },
                        !busy,
                        destructive = true,
                        contentDescription = stringResource(Res.string.account_remove_named, passkey.name),
                    )
                }
            }
    }
    when (passkeys.add) {
        AccountPasskeys.Add.Offered ->
            rows +=
                {
                    val none = passkeys.rows.isEmpty()
                    SettingRow(
                        title =
                            stringResource(if (none) Res.string.account_passkeys else Res.string.account_add_passkey),
                        detail = passkeys.note?.let { stringResource(it.label()) },
                        announce = true,
                    ) {
                        RowAction(
                            stringResource(if (none) Res.string.account_add_passkey else Res.string.account_add),
                            actions::addPasskey,
                            !busy,
                        )
                    }
                }
        AccountPasskeys.Add.Unsupported ->
            rows += { SettingRow(title = stringResource(Res.string.account_passkeys_unsupported), detail = null) }
        AccountPasskeys.Add.Unread, AccountPasskeys.Add.Hidden -> Unit
    }
    SettingsSection(stringResource(Res.string.account_two_step), rows)
}

private fun AccountPasskeys.Note.label(): StringResource =
    when (this) {
        AccountPasskeys.Note.Opening -> Res.string.account_passkey_opening
        AccountPasskeys.Note.Saving -> Res.string.account_passkey_saving
        AccountPasskeys.Note.NoneYet -> Res.string.account_passkeys_none
    }

/** "Synced · Added Dec 5, 2026", and "Last used Dec 8, 2026" under it, or "Not used yet". */
@Composable
private fun AccountPasskeyRow.description(): String {
    // "This device" names where it lives, so it stands in for "This device only" instead of repeating it.
    val kindName =
        stringResource(
            when (kind) {
                AccountPasskeyRow.Kind.SecurityKey -> Res.string.account_passkey_security_key
                AccountPasskeyRow.Kind.Synced -> Res.string.account_passkey_synced
                AccountPasskeyRow.Kind.ThisDevice -> Res.string.account_passkey_this_device
                AccountPasskeyRow.Kind.DeviceOnly -> Res.string.account_passkey_device_only
            },
        )
    val added = addedOn?.let { stringResource(Res.string.account_passkey_added, it.formatShortDate()) }
    val used =
        lastUsedOn?.let { stringResource(Res.string.account_passkey_last_used, it.formatShortDate()) }
            ?: stringResource(Res.string.account_passkey_never_used)
    val here = if (marksThisDevice) stringResource(Res.string.account_passkey_this_device) else null
    return listOfNotNull(listOfNotNull(here, kindName, added).joinToString(" · "), used).joinToString("\n")
}

@Composable
internal fun DevicesSection(
    devices: List<AccountDeviceRow>,
    busy: Boolean,
    actions: AccountActions,
) {
    val rows =
        devices.map { device ->
            val row: @Composable () -> Unit =
                {
                    val name = device.name ?: stringResource(Res.string.account_unknown_device)
                    SettingRow(title = name, detail = device.activity()) {
                        if (device.current) {
                            Tag(text = stringResource(Res.string.account_this_device))
                        } else {
                            RowAction(
                                stringResource(Res.string.account_sign_out_device),
                                { actions.viewModel?.revokeSession(device.id) },
                                !busy,
                                contentDescription = stringResource(Res.string.account_sign_out_device_named, name),
                            )
                        }
                    }
                }
            row
        }
    SettingsSection(stringResource(Res.string.account_devices), rows)
}

@Composable
private fun AccountDeviceRow.activity(): String? =
    when {
        activeNow -> stringResource(Res.string.account_active_now)
        else -> lastActiveOn?.let { stringResource(Res.string.account_last_active, it.formatShortDate()) }
    }

/** Sign out on every device: one quiet pill under the devices. This device's sign out is at the foot of Settings. */
@Composable
internal fun SignOutEverywhere(
    busy: Boolean,
    running: Boolean,
    actions: AccountActions,
) {
    // It waits for the backend to confirm, so the button shows progress while it does.
    TonalButton(onClick = { actions.viewModel?.signOutEverywhere() }, enabled = !busy) {
        Text(text = stringResource(Res.string.account_sign_out_everywhere), style = productType.label)
        if (running) ButtonProgress(color = foreground, modifier = Modifier.padding(start = Dimens.space2))
    }
}

/**
 * Deleting is its own quiet row at the foot of the page, behind a hairline: what it does, then the red link under it
 * (WebMSettingsSecurity). It opens a page that asks twice.
 */
@Composable
internal fun DeleteAccountRow(
    busy: Boolean,
    onDelete: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space1)) {
        Box(Modifier.fillMaxWidth().height(Dimens.one).background(divider))
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.micro),
        ) {
            Text(
                text = stringResource(Res.string.account_delete),
                style = productType.label.copy(fontWeight = FontWeight.SemiBold),
                color = textColor,
            )
            Text(
                text = stringResource(Res.string.account_delete_detail),
                style = productType.meta,
                color = textMuted,
            )
        }
        AuthLink(
            text = stringResource(Res.string.account_delete_action),
            onClick = onDelete,
            enabled = !busy,
            danger = true,
        )
    }
}
