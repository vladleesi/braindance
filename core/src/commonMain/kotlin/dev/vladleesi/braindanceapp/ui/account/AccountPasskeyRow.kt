// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import kotlinx.datetime.LocalDate

/**
 * One passkey. [marksThisDevice] says a synced passkey or a security key is the one this device holds, so its row names
 * this device before its kind. A passkey held only here has the [Kind.ThisDevice] kind instead. The dates are days in
 * the person's time zone, and [lastUsedOn] is null when it was never used.
 */
data class AccountPasskeyRow(
    val id: String,
    val name: String,
    val kind: Kind,
    val marksThisDevice: Boolean,
    val addedOn: LocalDate?,
    val lastUsedOn: LocalDate?,
) {
    enum class Kind {
        SecurityKey,
        Synced,
        ThisDevice,
        DeviceOnly,
    }
}
