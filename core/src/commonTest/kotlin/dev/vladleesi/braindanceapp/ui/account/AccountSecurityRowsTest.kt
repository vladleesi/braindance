// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import kotlin.test.Test
import kotlin.test.assertEquals

/** The Security card: the authenticator app, and recovery codes only while it is on. */
class AccountSecurityRowsTest {
    private fun security(
        authenticatorApp: Boolean,
        recoveryCodesLeft: Int = 0,
    ): List<AccountSecurityRow> {
        val account = account(authenticatorApp = authenticatorApp, recoveryCodesLeft = recoveryCodesLeft)
        return rowsOf(stateOf(loaded(account = account))).security
    }

    @Test
    fun withTheAuthenticatorOffOnlySettingItUpIsOffered() {
        val rows = security(authenticatorApp = false, recoveryCodesLeft = 8)

        assertEquals(
            listOf(
                AccountSecurityRow(
                    kind = AccountSecurityRow.Kind.Authenticator,
                    on = false,
                    recoveryCodesLeft = null,
                    action = AccountSecurityRow.Action.SetUp,
                ),
            ),
            rows,
            "recovery codes the account still holds are not listed without an authenticator",
        )
    }

    @Test
    fun withTheAuthenticatorOnItCanBeTurnedOffAndTheCodesReplaced() {
        val rows = security(authenticatorApp = true, recoveryCodesLeft = 8)

        assertEquals(
            listOf(
                AccountSecurityRow(
                    kind = AccountSecurityRow.Kind.Authenticator,
                    on = true,
                    recoveryCodesLeft = null,
                    action = AccountSecurityRow.Action.TurnOff,
                ),
                AccountSecurityRow(
                    kind = AccountSecurityRow.Kind.RecoveryCodes,
                    on = true,
                    recoveryCodesLeft = 8,
                    action = AccountSecurityRow.Action.NewCodes,
                ),
            ),
            rows,
        )
    }

    @Test
    fun noRecoveryCodesLeftIsStillListed() {
        val codes = security(authenticatorApp = true, recoveryCodesLeft = 0).last()

        assertEquals(AccountSecurityRow.Kind.RecoveryCodes, codes.kind)
        assertEquals(0, codes.recoveryCodesLeft)
        assertEquals(AccountSecurityRow.Action.NewCodes, codes.action)
    }
}
