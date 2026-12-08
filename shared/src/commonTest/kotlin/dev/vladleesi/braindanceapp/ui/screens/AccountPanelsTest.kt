// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.account_step_up_recent
import dev.vladleesi.braindanceapp.resources.account_step_up_recent_no_passkey
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountLoad
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountPanelsTest {
    private fun loaded(passkeys: Int) =
        AccountLoad.Loaded(
            account =
                Account(
                    id = "u",
                    displayName = null,
                    avatarUrl = null,
                    identities = emptyList(),
                    authenticatorApp = true,
                    recoveryCodesLeft = 3,
                    passkeys = passkeys,
                    hasPassword = true,
                ),
            sessions = emptyList(),
            passkeys = emptyList(),
        )

    @Test
    fun theStepUpOffersAPasskeyOnlyWhenTheAccountHasOne() {
        assertTrue(offersStepUpPasskey(true, loaded(passkeys = 1)))
        assertTrue(offersStepUpPasskey(true, loaded(passkeys = 4)))
        assertFalse(offersStepUpPasskey(true, loaded(passkeys = 0)), "none on the account")
    }

    @Test
    fun anAccountThatIsNotLoadedStillShowsTheLinkAndTheBackendDecides() {
        assertTrue(offersStepUpPasskey(true, AccountLoad.Loading))
        assertTrue(offersStepUpPasskey(true, AccountLoad.Failed(AuthProblem.Network)))
    }

    @Test
    fun aPlatformWithoutPasskeysNeverOffersOne() {
        assertFalse(offersStepUpPasskey(false, loaded(passkeys = 2)))
        assertFalse(offersStepUpPasskey(false, AccountLoad.Loading))
    }

    @Test
    fun theStepUpLineNamesAPasskeyOnlyWhenTheLinkShows() {
        val withLink = Res.string.account_step_up_recent
        val withoutLink = Res.string.account_step_up_recent_no_passkey
        val cases =
            mapOf(
                (true to loaded(passkeys = 1)) to withLink,
                (true to AccountLoad.Loading) to withLink,
                (true to loaded(passkeys = 0)) to withoutLink,
                (false to loaded(passkeys = 2)) to withoutLink,
                (false to AccountLoad.Loading) to withoutLink,
            )
        cases.forEach { (case, expected) ->
            val (platform, load) = case
            assertEquals(expected, stepUpRecentText(offersStepUpPasskey(platform, load)), "$platform $load")
        }
    }
}
