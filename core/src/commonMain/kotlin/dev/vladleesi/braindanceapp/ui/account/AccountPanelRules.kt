// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.utils.QrCode

/**
 * Whether the step-up offers a passkey: the platform can use one, and the account is not known to have none. While the
 * account is not loaded the answer is unknown, so the link still shows and the backend decides.
 */
fun offersStepUpPasskey(
    passkeysSupported: Boolean,
    load: AccountLoad,
): Boolean = passkeysSupported && (load as? AccountLoad.Loaded)?.account?.passkeys != 0

/**
 * The code to draw for this setup's link, or null when it is not an `otpauth://` link of a sensible length. Every
 * platform draws only what this returns, so none of them encodes a link of its own.
 */
fun AccountPanel.AuthenticatorSetup.scannableQrCode(): QrCode? =
    otpauthUri.takeIf { it.startsWith(OTPAUTH_SCHEME) && it.length <= MAX_OTPAUTH_LENGTH }?.let(QrCode::encodeOrNull)

/** The key for typing by hand, in groups of four. The clipboard takes [AccountPanel.AuthenticatorSetup.secret]. */
fun AccountPanel.AuthenticatorSetup.keyInGroups(): String = secret.chunked(KEY_GROUP).joinToString(" ")

private const val OTPAUTH_SCHEME = "otpauth://"

// The API's link is about 130 to 170 characters for a usual email, and at most about 504 for the longest email it
// accepts (254 characters, all escaped). A longer link is not one to draw, and the cap bounds the encoding work.
private const val MAX_OTPAUTH_LENGTH = 512
private const val KEY_GROUP = 4
