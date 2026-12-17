// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.IdentityProvider
import dev.vladleesi.braindanceapp.data.auth.LinkedIdentity
import dev.vladleesi.braindanceapp.data.auth.Passkey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** A session counts as active right now when it was used within this long. */
internal val ActiveNowWindow: Duration = 5.minutes

/**
 * The Account page's rows for [state], or null until the account is read. [now] and [zone] decide which sessions are
 * active now and which day a date falls on, so a test can fix both.
 */
internal fun accountRows(
    state: AccountUiState,
    options: AccountRowOptions,
    now: Instant,
    zone: TimeZone,
): AccountRows? {
    val loaded = state.load as? AccountLoad.Loaded ?: return null
    return AccountRows(
        heading = accountHeading(loaded.account, loaded.sessions),
        methods = methodRows(loaded.account, options),
        security = securityRows(loaded.account),
        passkeys = accountPasskeys(loaded, state, options, zone),
        devices = deviceRows(loaded.sessions, now, zone),
    )
}

private fun accountHeading(
    account: Account,
    sessions: List<DeviceSession>,
): AccountHeading {
    val signedInWith =
        when (sessions.firstOrNull { it.current }?.method) {
            "password", "email" -> AccountHeading.SignInMethod.Password
            "google" -> AccountHeading.SignInMethod.Google
            "apple" -> AccountHeading.SignInMethod.Apple
            "passkey" -> AccountHeading.SignInMethod.Passkey
            else -> null
        }
    val label =
        account.identities.firstNotNullOfOrNull { it.email?.takeIf(String::isNotBlank) }
            ?: account.displayName.orEmpty()
    return AccountHeading(label, signedInWith)
}

/** The email row, then Google and Apple when connected or connectable. Other providers are never listed. */
private fun methodRows(
    account: Account,
    options: AccountRowOptions,
): List<AccountMethodRow> {
    val email = account.identities.firstOrNull { it.provider == IdentityProvider.Email }
    val emailRow =
        if (email == null) {
            AccountMethodRow(
                method = AccountMethodRow.Method.Email,
                title = AccountMethodRow.Title.EmailAndPassword,
                detail = AccountMethodRow.Detail.NotAdded,
                address = null,
                action = AccountMethodRow.Action.AddEmail,
                identityId = null,
            )
        } else {
            connectedRow(
                method = AccountMethodRow.Method.Email,
                title =
                    if (account.hasPassword) {
                        AccountMethodRow.Title.EmailAndPassword
                    } else {
                        AccountMethodRow.Title.EmailNoPassword
                    },
                action =
                    if (account.hasPassword) {
                        AccountMethodRow.Action.ChangePassword
                    } else {
                        AccountMethodRow.Action.SetPassword
                    },
                identity = email,
            )
        }
    val google =
        providerRow(
            AccountMethodRow.Method.Google,
            AccountMethodRow.Title.Google,
            IdentityProvider.Google,
            account,
            options,
        )
    val apple =
        providerRow(
            AccountMethodRow.Method.Apple,
            AccountMethodRow.Title.Apple,
            IdentityProvider.Apple,
            account,
            options,
        ).takeIf { options.showApple }
    return listOfNotNull(emailRow, google, apple)
}

private fun providerRow(
    method: AccountMethodRow.Method,
    title: AccountMethodRow.Title,
    provider: IdentityProvider,
    account: Account,
    options: AccountRowOptions,
): AccountMethodRow? {
    val linked = account.identities.firstOrNull { it.provider == provider }
    return when {
        linked != null -> connectedRow(method, title, AccountMethodRow.Action.Remove, linked)
        method.provider in options.linkableProviders ->
            AccountMethodRow(
                method = method,
                title = title,
                detail = AccountMethodRow.Detail.NotConnected,
                address = null,
                action = AccountMethodRow.Action.Connect,
                identityId = null,
            )
        else -> null
    }
}

/** A connected method shows its address, or says it is connected when it has none worth showing. */
private fun connectedRow(
    method: AccountMethodRow.Method,
    title: AccountMethodRow.Title,
    action: AccountMethodRow.Action,
    identity: LinkedIdentity,
): AccountMethodRow {
    val address = identity.email?.takeIf(String::isNotBlank)
    return AccountMethodRow(
        method = method,
        title = title,
        detail = if (address != null) AccountMethodRow.Detail.Address else AccountMethodRow.Detail.Connected,
        address = address,
        action = action,
        identityId = identity.id,
    )
}

/** The authenticator app, and its recovery codes only while it is on. */
private fun securityRows(account: Account): List<AccountSecurityRow> =
    listOfNotNull(
        AccountSecurityRow(
            kind = AccountSecurityRow.Kind.Authenticator,
            on = account.authenticatorApp,
            recoveryCodesLeft = null,
            action =
                if (account.authenticatorApp) AccountSecurityRow.Action.TurnOff else AccountSecurityRow.Action.SetUp,
        ),
        AccountSecurityRow(
            kind = AccountSecurityRow.Kind.RecoveryCodes,
            on = true,
            recoveryCodesLeft = account.recoveryCodesLeft,
            action = AccountSecurityRow.Action.NewCodes,
        ).takeIf { account.authenticatorApp },
    )

private fun accountPasskeys(
    loaded: AccountLoad.Loaded,
    state: AccountUiState,
    options: AccountRowOptions,
    zone: TimeZone,
): AccountPasskeys {
    // Nothing was read, so "none" and Add would both be guesses, even while an add is under way.
    if (loaded.passkeysUnread) return AccountPasskeys(emptyList(), AccountPasskeys.Add.Unread, note = null)
    // With exactly one passkey known to be on this device, its row says so.
    val thisDevice = state.devicePasskeyIds.singleOrNull()
    val rows = loaded.passkeys.sortedByDescending { it.createdAt }.map { it.toRow(thisDevice, zone) }
    // A device that already holds one of the account's passkeys cannot make another, so Add is not offered there.
    val listedIds = loaded.passkeys.map { it.id }.toSet()
    val deviceHoldsOne = state.devicePasskeyIds.isNotEmpty() && state.devicePasskeyIds.all { it in listedIds }
    val add =
        when {
            options.passkeysSupported && !deviceHoldsOne -> AccountPasskeys.Add.Offered
            rows.isEmpty() -> AccountPasskeys.Add.Unsupported
            else -> AccountPasskeys.Add.Hidden
        }
    val note =
        when {
            add != AccountPasskeys.Add.Offered -> null
            state.passkeyStep == PasskeyStep.Opening -> AccountPasskeys.Note.Opening
            state.passkeyStep == PasskeyStep.Saving -> AccountPasskeys.Note.Saving
            rows.isEmpty() -> AccountPasskeys.Note.NoneYet
            else -> null
        }
    return AccountPasskeys(rows, add, note)
}

private fun Passkey.toRow(
    thisDevice: String?,
    zone: TimeZone,
): AccountPasskeyRow {
    val onThisDevice = id == thisDevice
    val kind =
        when {
            securityKey -> AccountPasskeyRow.Kind.SecurityKey
            synced -> AccountPasskeyRow.Kind.Synced
            onThisDevice -> AccountPasskeyRow.Kind.ThisDevice
            else -> AccountPasskeyRow.Kind.DeviceOnly
        }
    return AccountPasskeyRow(
        id = id,
        name = name,
        kind = kind,
        // "This device" names where a synced passkey or a security key lives, which its kind does not say.
        marksThisDevice = onThisDevice && (securityKey || synced),
        addedOn = createdAt?.dayIn(zone),
        lastUsedOn = lastUsedAt?.dayIn(zone),
    )
}

/** The current device first, the rest as the API listed them. */
private fun deviceRows(
    sessions: List<DeviceSession>,
    now: Instant,
    zone: TimeZone,
): List<AccountDeviceRow> =
    sessions.sortedByDescending { it.current }.map { session ->
        val lastUsed = session.lastUsed
        val activeNow = lastUsed != null && now - lastUsed < ActiveNowWindow
        AccountDeviceRow(
            id = session.id,
            name = session.deviceName,
            current = session.current,
            activeNow = activeNow,
            lastActiveOn = lastUsed?.takeUnless { activeNow }?.dayIn(zone),
        )
    }

private fun Instant.dayIn(zone: TimeZone): LocalDate = toLocalDateTime(zone).date
