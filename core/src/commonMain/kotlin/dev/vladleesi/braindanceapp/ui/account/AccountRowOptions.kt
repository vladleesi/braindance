// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.NativeProvider

/**
 * What the platform can do, which decides which rows the Account page offers. [linkableProviders] are the providers it
 * can connect, [passkeysSupported] whether it can make a passkey, and [showApple] whether Apple is listed at all. Apple
 * stays hidden everywhere until there is a paid Apple developer team, so a connected Apple identity is not listed
 * either.
 */
data class AccountRowOptions(
    val linkableProviders: Set<NativeProvider>,
    val passkeysSupported: Boolean,
    val showApple: Boolean,
)
