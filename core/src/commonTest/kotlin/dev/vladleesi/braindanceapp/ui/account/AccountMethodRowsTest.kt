// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.data.auth.Account
import dev.vladleesi.braindanceapp.data.auth.IdentityProvider
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The sign-in methods of the Account page: which rows exist, what each says and offers. */
class AccountMethodRowsTest {
    private fun methods(
        account: Account = account(),
        options: AccountRowOptions = options(),
    ) = rowsOf(stateOf(loaded(account = account)), options).methods

    private fun List<AccountMethodRow>.rowOf(method: AccountMethodRow.Method) = firstOrNull { it.method == method }

    @Test
    fun withNoEmailTheEmailRowAsksToAddOne() {
        val row = methods(account(identities = emptyList())).first()

        assertEquals(
            AccountMethodRow(
                method = AccountMethodRow.Method.Email,
                title = AccountMethodRow.Title.EmailAndPassword,
                detail = AccountMethodRow.Detail.NotAdded,
                address = null,
                action = AccountMethodRow.Action.AddEmail,
                identityId = null,
            ),
            row,
        )
    }

    @Test
    fun anEmailWithAPasswordCanChangeIt() {
        val row = methods(account(hasPassword = true)).first()

        assertEquals(AccountMethodRow.Title.EmailAndPassword, row.title)
        assertEquals(AccountMethodRow.Action.ChangePassword, row.action)
        assertEquals(AccountMethodRow.Detail.Address, row.detail)
        assertEquals("ann@example.test", row.address)
        assertEquals("id-Email", row.identityId)
    }

    @Test
    fun anEmailWithoutAPasswordCanSetOne() {
        val row = methods(account(hasPassword = false)).first()

        assertEquals(AccountMethodRow.Title.EmailNoPassword, row.title)
        assertEquals(AccountMethodRow.Action.SetPassword, row.action)
    }

    @Test
    fun theFirstOfTwoEmailIdentitiesIsTheOneListed() {
        val account =
            account(
                identities =
                    listOf(
                        identity(IdentityProvider.Email, "first@example.test", id = "1"),
                        identity(IdentityProvider.Email, "second@example.test", id = "2"),
                    ),
            )

        val emails = methods(account).filter { it.method == AccountMethodRow.Method.Email }

        assertEquals(listOf("first@example.test"), emails.map { it.address })
        assertEquals(listOf("1"), emails.map { it.identityId })
    }

    @Test
    fun aConnectedMethodWithNoUsableAddressSaysConnected() {
        listOf(null, "", "   ").forEach { address ->
            val account =
                account(
                    identities =
                        listOf(
                            identity(IdentityProvider.Email, address, id = "1"),
                            identity(IdentityProvider.Google, address, id = "2"),
                        ),
                )

            methods(account).forEach { row ->
                assertEquals(AccountMethodRow.Detail.Connected, row.detail, "${row.method} with address '$address'")
                assertNull(row.address, "${row.method} with address '$address'")
            }
        }
    }

    @Test
    fun googleIsHiddenWhenItIsNeitherLinkedNorLinkable() {
        val rows = methods(options = options(linkable = emptySet()))

        assertEquals(listOf(AccountMethodRow.Method.Email), rows.map { it.method })
    }

    @Test
    fun googleThatCanBeLinkedOffersConnect() {
        val row = methods().rowOf(AccountMethodRow.Method.Google)

        assertEquals(
            AccountMethodRow(
                method = AccountMethodRow.Method.Google,
                title = AccountMethodRow.Title.Google,
                detail = AccountMethodRow.Detail.NotConnected,
                address = null,
                action = AccountMethodRow.Action.Connect,
                identityId = null,
            ),
            row,
        )
    }

    @Test
    fun linkedGoogleOffersRemoveWithItsIdentityEvenWhenItCannotBeLinkedHere() {
        val account =
            account(
                identities =
                    listOf(
                        identity(IdentityProvider.Email, "ann@example.test", id = "1"),
                        identity(IdentityProvider.Google, "ann@gmail.example.test", id = "g1"),
                    ),
            )

        listOf(setOf(NativeProvider.Google), emptySet()).forEach { linkable ->
            val row = methods(account, options(linkable = linkable)).rowOf(AccountMethodRow.Method.Google)

            assertEquals(AccountMethodRow.Action.Remove, row?.action, "linkable $linkable")
            assertEquals("g1", row?.identityId)
            assertEquals("ann@gmail.example.test", row?.address)
            assertEquals(AccountMethodRow.Detail.Address, row?.detail)
        }
    }

    @Test
    fun appleIsNeverListedWhenItIsHiddenEvenIfItIsLinkedAndLinkable() {
        val account =
            account(
                identities =
                    listOf(
                        identity(IdentityProvider.Email, "ann@example.test", id = "1"),
                        identity(IdentityProvider.Apple, "ann@privaterelay.example.test", id = "a1"),
                    ),
            )
        val linkable = setOf(NativeProvider.Google, NativeProvider.Apple)

        val rows = methods(account, options(linkable = linkable, showApple = false))

        assertEquals(listOf(AccountMethodRow.Method.Email, AccountMethodRow.Method.Google), rows.map { it.method })
    }

    @Test
    fun appleShownWhenAllowedOffersRemoveOrConnect() {
        val linked =
            account(
                identities =
                    listOf(
                        identity(IdentityProvider.Email, "ann@example.test", id = "1"),
                        identity(IdentityProvider.Apple, "ann@privaterelay.example.test", id = "a1"),
                    ),
            )
        val allowed = options(linkable = setOf(NativeProvider.Apple), showApple = true)

        val remove = methods(linked, allowed).rowOf(AccountMethodRow.Method.Apple)
        val connect = methods(account(), allowed).rowOf(AccountMethodRow.Method.Apple)
        val unlinkable = methods(account(), options(linkable = emptySet(), showApple = true))

        assertEquals(AccountMethodRow.Action.Remove, remove?.action)
        assertEquals("a1", remove?.identityId)
        assertEquals(AccountMethodRow.Title.Apple, remove?.title)
        assertEquals(AccountMethodRow.Action.Connect, connect?.action)
        assertEquals(AccountMethodRow.Detail.NotConnected, connect?.detail)
        assertNull(unlinkable.rowOf(AccountMethodRow.Method.Apple), "neither linked nor linkable")
    }

    @Test
    fun theRowsComeInOrderAndOtherProvidersAreNeverListed() {
        val account =
            account(
                identities =
                    listOf(
                        identity(IdentityProvider.Other, "other@example.test", id = "o"),
                        identity(IdentityProvider.Apple, "ann@privaterelay.example.test", id = "a1"),
                        identity(IdentityProvider.Google, "ann@gmail.example.test", id = "g1"),
                        identity(IdentityProvider.Email, "ann@example.test", id = "e1"),
                    ),
            )

        val rows = methods(account, options(linkable = emptySet(), showApple = true))

        assertEquals(
            listOf(AccountMethodRow.Method.Email, AccountMethodRow.Method.Google, AccountMethodRow.Method.Apple),
            rows.map { it.method },
        )
        assertEquals(listOf("e1", "g1", "a1"), rows.map { it.identityId })
    }

    @Test
    fun theProviderOfAMethodIsTheOneThatConnectsIt() {
        assertNull(AccountMethodRow.Method.Email.provider)
        assertEquals(NativeProvider.Google, AccountMethodRow.Method.Google.provider)
        assertEquals(NativeProvider.Apple, AccountMethodRow.Method.Apple.provider)
    }
}
