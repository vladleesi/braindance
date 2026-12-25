// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.IdentityProvider
import dev.vladleesi.braindanceapp.data.auth.LinkedIdentity
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.Passkey
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlin.time.Instant

/*
 * What the Account row tests share. Every time is built from an offset, never a named zone, because JS has no time zone
 * database.
 */

/** The moment the tests call now: December 16, 2026 at 12:00 UTC. */
internal val Now: Instant = Instant.parse("2026-12-16T12:00:00Z")

internal val Utc: TimeZone = TimeZone.UTC

internal fun offset(
    hours: Int,
    minutes: Int = 0,
): TimeZone = UtcOffset(hours = hours, minutes = minutes).asTimeZone()

internal fun identity(
    provider: IdentityProvider,
    email: String? = "$provider@example.test",
    id: String = "id-$provider",
) = LinkedIdentity(id = id, provider = provider, email = email, privateEmail = false)

internal fun account(
    identities: List<LinkedIdentity> = listOf(identity(IdentityProvider.Email, "ann@example.test")),
    displayName: String? = "Ann",
    hasPassword: Boolean = true,
    authenticatorApp: Boolean = false,
    recoveryCodesLeft: Int = 0,
) = Account(
    id = "u",
    displayName = displayName,
    avatarUrl = null,
    identities = identities,
    authenticatorApp = authenticatorApp,
    recoveryCodesLeft = recoveryCodesLeft,
    passkeys = 0,
    hasPassword = hasPassword,
)

internal fun session(
    id: String,
    lastUsed: Instant? = Now,
    current: Boolean = false,
    method: String = "password",
    deviceName: String? = "Device $id",
) = DeviceSession(
    id = id,
    deviceName = deviceName,
    userAgent = null,
    method = method,
    lastUsed = lastUsed,
    current = current,
)

internal fun passkey(
    id: String,
    createdAt: Instant? = Instant.parse("2026-12-01T10:00:00Z"),
    lastUsedAt: Instant? = null,
    synced: Boolean = false,
    securityKey: Boolean = false,
) = Passkey(
    id = id,
    name = "Passkey $id",
    createdAt = createdAt,
    lastUsedAt = lastUsedAt,
    synced = synced,
    securityKey = securityKey,
)

internal fun loaded(
    account: Account = account(),
    sessions: List<DeviceSession> = listOf(session("s", current = true)),
    passkeys: List<Passkey> = emptyList(),
    passkeysUnread: Boolean = false,
) = AccountLoad.Loaded(account, sessions, passkeys, passkeysUnread)

internal fun stateOf(
    load: AccountLoad = loaded(),
    devicePasskeyIds: List<String> = emptyList(),
    passkeyStep: PasskeyStep = PasskeyStep.Idle,
) = AccountUiState(load = load, devicePasskeyIds = devicePasskeyIds, passkeyStep = passkeyStep)

/** Options of a browser or app that can connect Google and make passkeys, listing Apple unless [showApple] is off. */
internal fun options(
    linkable: Set<NativeProvider> = setOf(NativeProvider.Google),
    passkeysSupported: Boolean = true,
    showApple: Boolean = true,
) = AccountRowOptions(linkable, passkeysSupported, showApple)

/** The rows for [state], which must be loaded. */
internal fun rowsOf(
    state: AccountUiState = stateOf(),
    options: AccountRowOptions = options(),
    now: Instant = Now,
    zone: TimeZone = Utc,
): AccountRows = checkNotNull(accountRows(state, options, now, zone)) { "the state is not loaded" }
