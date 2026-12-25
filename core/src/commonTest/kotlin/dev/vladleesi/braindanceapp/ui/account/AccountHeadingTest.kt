// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.IdentityProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The header of the Account page: who it is and how this device signed in. */
class AccountHeadingTest {
    private fun heading(
        account: Account = account(),
        vararg sessions: DeviceSession,
    ) = rowsOf(stateOf(loaded(account = account, sessions = sessions.toList()))).heading

    @Test
    fun theFirstAddressWinsOverTheName() {
        val account =
            account(
                identities =
                    listOf(
                        identity(IdentityProvider.Email, "first@example.test", id = "1"),
                        identity(IdentityProvider.Google, "second@example.test", id = "2"),
                    ),
                displayName = "Ann",
            )

        assertEquals("first@example.test", heading(account).label)
    }

    @Test
    fun blankAndMissingAddressesAreSkipped() {
        val account =
            account(
                identities =
                    listOf(
                        identity(IdentityProvider.Email, null, id = "1"),
                        identity(IdentityProvider.Google, "  ", id = "2"),
                        identity(IdentityProvider.Apple, "third@example.test", id = "3"),
                    ),
            )

        assertEquals("third@example.test", heading(account).label)
    }

    @Test
    fun withNoAddressTheNameIsTheLabelAndWithNoNameItIsEmpty() {
        val noAddress = listOf(identity(IdentityProvider.Email, null))

        assertEquals("Ann", heading(account(identities = noAddress, displayName = "Ann")).label)
        assertEquals("", heading(account(identities = noAddress, displayName = null)).label)
        assertEquals("", heading(account(identities = emptyList(), displayName = null)).label)
    }

    @Test
    fun theMethodOfTheCurrentSessionNamesHowThisDeviceSignedIn() {
        val methods =
            mapOf(
                "password" to AccountHeading.SignInMethod.Password,
                "email" to AccountHeading.SignInMethod.Password,
                "google" to AccountHeading.SignInMethod.Google,
                "apple" to AccountHeading.SignInMethod.Apple,
                "passkey" to AccountHeading.SignInMethod.Passkey,
            )

        methods.forEach { (method, expected) ->
            assertEquals(
                expected,
                heading(account(), session("s", current = true, method = method)).signedInWith,
                method,
            )
        }
    }

    @Test
    fun aMethodThePageDoesNotNameIsLeftOut() {
        assertNull(heading(account(), session("s", current = true, method = "sms")).signedInWith)
        assertNull(heading(account(), session("s", current = true, method = "")).signedInWith)
    }

    @Test
    fun onlyTheCurrentSessionCounts() {
        val sessions =
            arrayOf(
                session("a", current = false, method = "google"),
                session("b", current = true, method = "passkey"),
                session("c", current = false, method = "apple"),
            )

        assertEquals(AccountHeading.SignInMethod.Passkey, heading(account(), *sessions).signedInWith)
        assertNull(heading(account(), session("a", method = "google")).signedInWith, "no current session")
    }

    @Test
    fun theFirstOfSeveralCurrentSessionsIsTheOneUsed() {
        val sessions =
            arrayOf(
                session("a", current = true, method = "google"),
                session("b", current = true, method = "passkey"),
            )

        assertEquals(AccountHeading.SignInMethod.Google, heading(account(), *sessions).signedInWith)
    }
}
