// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.IdentityProvider
import dev.vladleesi.braindanceapp.data.auth.LinkedIdentity
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.Passkey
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
import dev.vladleesi.braindanceapp.resources.account_method_other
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
import dev.vladleesi.braindanceapp.resources.account_security
import dev.vladleesi.braindanceapp.resources.account_sign_out
import dev.vladleesi.braindanceapp.resources.account_sign_out_device
import dev.vladleesi.braindanceapp.resources.account_sign_out_everywhere
import dev.vladleesi.braindanceapp.resources.account_signed_in_with
import dev.vladleesi.braindanceapp.resources.account_this_device
import dev.vladleesi.braindanceapp.resources.account_unknown_device
import dev.vladleesi.braindanceapp.resources.account_via_apple
import dev.vladleesi.braindanceapp.resources.account_via_google
import dev.vladleesi.braindanceapp.resources.account_via_passkey
import dev.vladleesi.braindanceapp.resources.account_via_password
import dev.vladleesi.braindanceapp.resources.auth_try_again
import dev.vladleesi.braindanceapp.ui.auth.AuthLink
import dev.vladleesi.braindanceapp.ui.components.ButtonSize
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.UserAvatar
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountPanel
import dev.vladleesi.braindanceapp.ui.viewmodels.PasskeyStep
import dev.vladleesi.braindanceapp.utils.formatShortDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import dev.vladleesi.braindanceapp.ui.style.text as textColor

private val AvatarSize = 56.dp

/** A session counts as active right now when it was used within this long. */
private val ActiveNowWindow = 5.minutes

/** The address to show for the account, falling back to the name and then to nothing. */
internal fun Account.label(): String =
    identities.firstNotNullOfOrNull { it.email?.takeIf(String::isNotBlank) } ?: displayName.orEmpty()

/** The account, as the guide opens the page: avatar, who it is, and how this device signed in. */
@Composable
internal fun AccountHeader(
    account: Account,
    sessions: List<DeviceSession>,
) {
    val via = sessions.firstOrNull { it.current }?.method?.signInLabel()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        modifier = Modifier.fillMaxWidth(),
    ) {
        UserAvatar(size = AvatarSize)
        Column(Modifier.weight(1f)) {
            Text(
                text = account.label(),
                style = productType.h3,
                color = textColor,
                modifier = Modifier.semantics { heading() },
            )
            if (via != null) {
                Text(
                    text = stringResource(Res.string.account_signed_in_with, stringResource(via)),
                    style = productType.meta,
                    color = textMuted,
                )
            }
        }
    }
}

private fun String.signInLabel(): StringResource? =
    when (this) {
        "password", "email" -> Res.string.account_via_password
        "google" -> Res.string.account_via_google
        "apple" -> Res.string.account_via_apple
        "passkey" -> Res.string.account_via_passkey
        else -> null
    }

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

/**
 * A setting: its name, its state under it, and an action at the end. A [compact] row is for a list of like things
 * (passkeys, devices), where many rows stack: less air above and below, the same text.
 */
@Composable
internal fun SettingRow(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    /** The row's text is announced politely when it changes, such as a waiting state that appears under the title. */
    announce: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        modifier = modifier.fillMaxWidth().padding(vertical = if (compact) Dimens.space3 else Dimens.space4),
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

/** The pill at the end of a row. [destructive] colors the label for an action that removes something. */
@Composable
internal fun RowAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    destructive: Boolean = false,
) {
    TonalButton(onClick = onClick, enabled = enabled, size = ButtonSize.Compact) {
        Text(
            text = text,
            style = productType.label.copy(fontWeight = FontWeight.SemiBold),
            color = if (destructive && enabled) danger else textColor,
        )
    }
}

@Composable
internal fun MethodsSection(
    account: Account,
    busy: Boolean,
    actions: AccountActions,
) {
    val viewModel = actions.viewModel
    val email = account.identities.firstOrNull { it.provider == IdentityProvider.Email }
    val rows = mutableListOf<@Composable () -> Unit>()
    rows +=
        {
            if (email == null) {
                SettingRow(
                    stringResource(Res.string.account_method_email),
                    stringResource(Res.string.account_email_not_added),
                ) {
                    RowAction(
                        stringResource(Res.string.account_add_email),
                        { viewModel?.showPanel(AccountPanel.AddEmail(codeSentTo = null)) },
                        !busy,
                    )
                }
            } else {
                SettingRow(stringResource(email.label(account.hasPassword)), email.email) {
                    val passwordAction =
                        if (account.hasPassword) Res.string.account_password_change else Res.string.account_password_set
                    RowAction(
                        stringResource(passwordAction),
                        { viewModel?.showPanel(AccountPanel.SetPassword(changing = account.hasPassword)) },
                        !busy,
                    )
                }
            }
        }
    // Only providers the person can act on here: one already linked, or one this device can link.
    PROVIDERS.forEach { (native, identity) ->
        val linked = account.identities.firstOrNull { it.provider == identity }
        if (linked != null || native in actions.linkable) {
            rows +=
                {
                    SettingRow(
                        title = stringResource(identity.methodLabel()),
                        detail =
                            linked?.let { it.email ?: stringResource(Res.string.account_connected) }
                                ?: stringResource(Res.string.account_not_connected),
                    ) {
                        if (linked != null) {
                            RowAction(
                                stringResource(Res.string.account_remove),
                                { viewModel?.unlink(linked.id) },
                                !busy,
                                destructive = true,
                            )
                        } else {
                            RowAction(stringResource(Res.string.account_connect), { actions.link(native) }, !busy)
                        }
                    }
                }
        }
    }
    SettingsSection(stringResource(Res.string.account_methods), rows)
}

private val PROVIDERS =
    listOf(
        NativeProvider.Google to IdentityProvider.Google,
        NativeProvider.Apple to IdentityProvider.Apple,
    )

private fun IdentityProvider.methodLabel() =
    when (this) {
        IdentityProvider.Google -> Res.string.account_method_google
        IdentityProvider.Apple -> Res.string.account_method_apple
        IdentityProvider.Email -> Res.string.account_method_email
        IdentityProvider.Other -> Res.string.account_method_other
    }

internal fun LinkedIdentity.label(hasPassword: Boolean) =
    when (provider) {
        IdentityProvider.Email ->
            if (hasPassword) Res.string.account_method_email else Res.string.account_method_email_no_password
        else -> provider.methodLabel()
    }

@Composable
internal fun SecuritySection(
    account: Account,
    busy: Boolean,
    actions: AccountActions,
) {
    val viewModel = actions.viewModel
    val rows = mutableListOf<@Composable () -> Unit>()
    rows +=
        {
            SettingRow(
                title = stringResource(Res.string.account_authenticator),
                detail =
                    stringResource(
                        if (account.authenticatorApp) {
                            Res.string.account_authenticator_on_detail
                        } else {
                            Res.string.account_authenticator_off_detail
                        },
                    ),
            ) {
                if (account.authenticatorApp) {
                    RowAction(
                        stringResource(Res.string.account_authenticator_turn_off),
                        { viewModel?.turnOffAuthenticator() },
                        !busy,
                        destructive = true,
                    )
                } else {
                    RowAction(
                        stringResource(Res.string.account_authenticator_setup),
                        { viewModel?.startAuthenticatorSetup() },
                        !busy,
                    )
                }
            }
        }
    if (account.authenticatorApp) {
        rows +=
            {
                SettingRow(
                    stringResource(Res.string.account_recovery_codes),
                    stringResource(Res.string.account_recovery_left, account.recoveryCodesLeft),
                ) {
                    RowAction(
                        stringResource(Res.string.account_recovery_new),
                        { viewModel?.showPanel(AccountPanel.ConfirmNewRecoveryCodes) },
                        !busy,
                    )
                }
            }
    }
    SettingsSection(stringResource(Res.string.account_security), rows)
}

/**
 * The passkeys on their own list, one row each: its name (the device it was made on, unless renamed), what kind it is,
 * when it was added and last used, and Remove. Adding one is the last row, with a hint when there are none yet.
 */
@Composable
internal fun PasskeysSection(
    passkeys: List<Passkey>,
    busy: Boolean,
    actions: AccountActions,
    deviceIds: List<String> = emptyList(),
    step: PasskeyStep = PasskeyStep.Idle,
    unread: Boolean = false,
) {
    val viewModel = actions.viewModel
    if (unread) {
        // Nothing was read, so "no passkeys" and Add would both be guesses.
        SettingsSection(
            stringResource(Res.string.account_passkeys),
            listOf {
                SettingRow(title = stringResource(Res.string.account_passkeys_unread), detail = null) {
                    RowAction(stringResource(Res.string.auth_try_again), { viewModel?.reload() }, !busy)
                }
            },
        )
        return
    }
    val rows = mutableListOf<@Composable () -> Unit>()
    // With exactly one passkey known to be on this device, its row says so.
    val thisDevice = deviceIds.singleOrNull()
    passkeys.sortedByDescending { it.createdAt }.forEach { passkey ->
        rows +=
            {
                SettingRow(
                    title = passkey.name,
                    detail = passkey.description(onThisDevice = passkey.id == thisDevice),
                    compact = true,
                ) {
                    RowAction(
                        stringResource(Res.string.account_remove),
                        { viewModel?.removePasskey(passkey.id) },
                        !busy,
                        destructive = true,
                    )
                }
            }
    }
    // A device that already holds one of the account's passkeys cannot make another, so Add is not offered there.
    val listedIds = passkeys.map { it.id }.toSet()
    val deviceHoldsOne = deviceIds.isNotEmpty() && deviceIds.all { it in listedIds }
    if (actions.passkeys && !deviceHoldsOne) {
        rows +=
            {
                val waiting =
                    when (step) {
                        PasskeyStep.Opening -> stringResource(Res.string.account_passkey_opening)
                        PasskeyStep.Saving -> stringResource(Res.string.account_passkey_saving)
                        PasskeyStep.Idle -> null
                    }
                SettingRow(
                    title = stringResource(Res.string.account_add_passkey),
                    detail =
                        waiting ?: if (passkeys.isEmpty()) stringResource(Res.string.account_passkeys_none) else null,
                    announce = true,
                ) {
                    RowAction(stringResource(Res.string.account_add), actions::addPasskey, !busy)
                }
            }
    } else if (passkeys.isEmpty()) {
        rows += { SettingRow(title = stringResource(Res.string.account_passkeys_unsupported), detail = null) }
    }
    SettingsSection(stringResource(Res.string.account_passkeys), rows)
}

/** "Synced · Added 5 Dec", and "Last used 8 Dec" under it, or "Not used yet". */
@Composable
private fun Passkey.description(onThisDevice: Boolean): String {
    // "This device" names where it lives, so it stands in for "This device only" instead of repeating it.
    val kind =
        stringResource(
            when {
                securityKey -> Res.string.account_passkey_security_key
                synced -> Res.string.account_passkey_synced
                onThisDevice -> Res.string.account_passkey_this_device
                else -> Res.string.account_passkey_device_only
            },
        )
    val added = createdAt?.let { stringResource(Res.string.account_passkey_added, it.dayLabel()) }
    val used =
        lastUsedAt?.let { stringResource(Res.string.account_passkey_last_used, it.dayLabel()) }
            ?: stringResource(Res.string.account_passkey_never_used)
    val keepsKindName = securityKey || synced
    val here = if (onThisDevice && keepsKindName) stringResource(Res.string.account_passkey_this_device) else null
    return listOfNotNull(listOfNotNull(here, kind, added).joinToString(" · "), used).joinToString("\n")
}

@Composable
internal fun DevicesSection(
    sessions: List<DeviceSession>,
    busy: Boolean,
    actions: AccountActions,
) {
    val rows =
        sessions.sortedByDescending { it.current }.map { session ->
            val row: @Composable () -> Unit =
                {
                    SettingRow(
                        title = session.deviceName ?: stringResource(Res.string.account_unknown_device),
                        detail = session.lastUsed?.activity(),
                        compact = true,
                    ) {
                        if (session.current) {
                            Tag(text = stringResource(Res.string.account_this_device))
                        } else {
                            RowAction(
                                stringResource(Res.string.account_sign_out_device),
                                { actions.viewModel?.revokeSession(session.id) },
                                !busy,
                            )
                        }
                    }
                }
            row
        }
    SettingsSection(stringResource(Res.string.account_devices), rows)
}

@Composable
private fun Instant.activity(): String =
    if (Clock.System.now() - this < ActiveNowWindow) {
        stringResource(Res.string.account_active_now)
    } else {
        stringResource(Res.string.account_last_active, dayLabel())
    }

@Composable
private fun Instant.dayLabel(): String = toLocalDateTime(TimeZone.currentSystemDefault()).date.formatShortDate()

/** Sign out here, or everywhere: two quiet pills side by side, wrapping on narrow screens. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SignOutActions(
    busy: Boolean,
    actions: AccountActions,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
        modifier = Modifier.fillMaxWidth(),
    ) {
        TonalButton(onClick = { actions.viewModel?.signOut() }, enabled = !busy) {
            Text(text = stringResource(Res.string.account_sign_out), style = productType.label)
        }
        TonalButton(onClick = { actions.viewModel?.signOutEverywhere() }, enabled = !busy) {
            Text(text = stringResource(Res.string.account_sign_out_everywhere), style = productType.label)
        }
    }
}

/** Deleting is its own quiet row at the foot of the page, behind a hairline, and opens a page that asks twice. */
@Composable
internal fun DeleteAccountRow(
    busy: Boolean,
    onDelete: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(Dimens.one).background(divider))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
            modifier = Modifier.fillMaxWidth().padding(top = Dimens.space4),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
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
}
