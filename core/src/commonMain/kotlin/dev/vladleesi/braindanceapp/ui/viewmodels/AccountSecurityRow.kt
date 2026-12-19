// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

/**
 * A row of Account's Security card: the authenticator app, and with it the recovery codes. [recoveryCodesLeft] is set
 * only for the recovery codes row.
 */
data class AccountSecurityRow(
    val kind: Kind,
    val on: Boolean,
    val recoveryCodesLeft: Int?,
    val action: Action,
) {
    enum class Kind {
        Authenticator,
        RecoveryCodes,
    }

    enum class Action {
        SetUp,
        TurnOff,
        NewCodes,
    }
}
