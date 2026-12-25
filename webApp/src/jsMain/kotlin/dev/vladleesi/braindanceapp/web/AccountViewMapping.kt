// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.account.AccountDeviceRow
import dev.vladleesi.braindanceapp.ui.account.AccountHeading
import dev.vladleesi.braindanceapp.ui.account.AccountMethodRow
import dev.vladleesi.braindanceapp.ui.account.AccountPasskeyRow
import dev.vladleesi.braindanceapp.ui.account.AccountPasskeys
import dev.vladleesi.braindanceapp.ui.account.AccountSecurityRow
import dev.vladleesi.braindanceapp.utils.formatShortDate

/*
 * The Account page's rows as the page reads them: kinds as exported enums, dates as "Dec 31, 2026". The rules that make
 * the rows live in core, so nothing here decides anything.
 */

internal fun AccountHeading.SignInMethod.toView(): SignInMethodKind =
    when (this) {
        AccountHeading.SignInMethod.Password -> SignInMethodKind.Password
        AccountHeading.SignInMethod.Google -> SignInMethodKind.Google
        AccountHeading.SignInMethod.Apple -> SignInMethodKind.Apple
        AccountHeading.SignInMethod.Passkey -> SignInMethodKind.Passkey
    }

internal fun AccountMethodRow.toView(): MethodRow =
    MethodRow(
        kind = method.toView(),
        title = title.toView(),
        detail = detail.toView(),
        address = address,
        action = action.toView(),
    )

internal fun MethodKind.toModel(): AccountMethodRow.Method =
    when (this) {
        MethodKind.Email -> AccountMethodRow.Method.Email
        MethodKind.Google -> AccountMethodRow.Method.Google
        MethodKind.Apple -> AccountMethodRow.Method.Apple
    }

private fun AccountMethodRow.Method.toView(): MethodKind =
    when (this) {
        AccountMethodRow.Method.Email -> MethodKind.Email
        AccountMethodRow.Method.Google -> MethodKind.Google
        AccountMethodRow.Method.Apple -> MethodKind.Apple
    }

private fun AccountMethodRow.Title.toView(): MethodTitleKind =
    when (this) {
        AccountMethodRow.Title.EmailAndPassword -> MethodTitleKind.EmailAndPassword
        AccountMethodRow.Title.EmailNoPassword -> MethodTitleKind.EmailNoPassword
        AccountMethodRow.Title.Google -> MethodTitleKind.Google
        AccountMethodRow.Title.Apple -> MethodTitleKind.Apple
    }

private fun AccountMethodRow.Detail.toView(): MethodDetailKind =
    when (this) {
        AccountMethodRow.Detail.Address -> MethodDetailKind.Address
        AccountMethodRow.Detail.Connected -> MethodDetailKind.Connected
        AccountMethodRow.Detail.NotConnected -> MethodDetailKind.NotConnected
        AccountMethodRow.Detail.NotAdded -> MethodDetailKind.NotAdded
    }

private fun AccountMethodRow.Action.toView(): MethodActionKind =
    when (this) {
        AccountMethodRow.Action.AddEmail -> MethodActionKind.AddEmail
        AccountMethodRow.Action.SetPassword -> MethodActionKind.SetPassword
        AccountMethodRow.Action.ChangePassword -> MethodActionKind.ChangePassword
        AccountMethodRow.Action.Connect -> MethodActionKind.Connect
        AccountMethodRow.Action.Remove -> MethodActionKind.Remove
    }

internal fun AccountSecurityRow.toView(): SecurityRow =
    SecurityRow(
        kind =
            when (kind) {
                AccountSecurityRow.Kind.Authenticator -> SecurityRowKind.Authenticator
                AccountSecurityRow.Kind.RecoveryCodes -> SecurityRowKind.RecoveryCodes
            },
        on = on,
        recoveryCodesLeft = recoveryCodesLeft,
        action =
            when (action) {
                AccountSecurityRow.Action.SetUp -> SecurityActionKind.SetUp
                AccountSecurityRow.Action.TurnOff -> SecurityActionKind.TurnOff
                AccountSecurityRow.Action.NewCodes -> SecurityActionKind.NewCodes
            },
    )

internal fun AccountPasskeyRow.toView(): PasskeyRow =
    PasskeyRow(
        row = this,
        kind =
            when (kind) {
                AccountPasskeyRow.Kind.SecurityKey -> PasskeyKindKey.SecurityKey
                AccountPasskeyRow.Kind.Synced -> PasskeyKindKey.Synced
                AccountPasskeyRow.Kind.ThisDevice -> PasskeyKindKey.ThisDevice
                AccountPasskeyRow.Kind.DeviceOnly -> PasskeyKindKey.DeviceOnly
            },
    )

internal fun AccountPasskeys.Add.toView(): PasskeyAddKind =
    when (this) {
        AccountPasskeys.Add.Unread -> PasskeyAddKind.Unread
        AccountPasskeys.Add.Offered -> PasskeyAddKind.Offered
        AccountPasskeys.Add.Unsupported -> PasskeyAddKind.Unsupported
        AccountPasskeys.Add.Hidden -> PasskeyAddKind.Hidden
    }

internal fun AccountPasskeys.Note.toView(): PasskeyNoteKind =
    when (this) {
        AccountPasskeys.Note.Opening -> PasskeyNoteKind.Opening
        AccountPasskeys.Note.Saving -> PasskeyNoteKind.Saving
        AccountPasskeys.Note.NoneYet -> PasskeyNoteKind.NoneYet
    }

internal fun AccountDeviceRow.toView(): DeviceRow =
    DeviceRow(
        id = id,
        name = name,
        current = current,
        activeNow = activeNow,
        lastActiveOn = lastActiveOn?.formatShortDate(),
    )
