// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.browser.window
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class BrowserTokenStoreTest {
    @AfterTest
    fun cleanUp() {
        window.localStorage.clear()
    }

    @Test
    fun tokensStayInMemoryAndStorageKeepsOnlyTheFlag() =
        runTest {
            val store = BrowserTokenStore()
            store.write(StoredSession("user", "refresh-secret", "access-secret", 1_800_000_000))

            val stored =
                (0 until window.localStorage.length).joinToString { index ->
                    val key = window.localStorage.key(index).orEmpty()
                    key + "=" + window.localStorage.getItem(key)
                }
            assertFalse("secret" in stored, "no token in localStorage: $stored")
            assertEquals("access-secret", store.read()?.accessToken)
            assertNull(store.read()?.refreshToken, "the refresh token lives only in the HttpOnly cookie")
        }

    @Test
    fun aNewPageKnowsToRefreshButHasNoToken() =
        runTest {
            BrowserTokenStore().write(StoredSession("user", null, "access-secret", 1_800_000_000))

            val nextPage = BrowserTokenStore().read()

            assertEquals("user", nextPage?.userId)
            assertNull(nextPage?.accessToken, "the next page refreshes through the cookie")
        }

    @Test
    fun signingOutForgetsTheFlag() =
        runTest {
            val store = BrowserTokenStore()
            store.write(StoredSession("user", null, "a", 1_800_000_000))
            store.clear()

            assertNull(BrowserTokenStore().read())
        }

    @Test
    fun theDevicePasskeyIdsAreKeptBesideTheFlagAndComeBackForTheSameUser() =
        runTest {
            BrowserTokenStore().write(StoredSession("user", null, "a", 1_800_000_000, passkeyIds = listOf("p1", "p2")))

            assertEquals(listOf("p1", "p2"), BrowserTokenStore().read()?.passkeyIds)
            assertEquals("""{"u":"user","ids":["p1","p2"]}""", window.localStorage.getItem("braindance.passkeys"))
        }

    @Test
    fun noIdsMeansNoKeyAndSigningOutRemovesBothKeys() =
        runTest {
            val store = BrowserTokenStore()
            store.write(StoredSession("user", null, "a", 1_800_000_000))
            assertNull(window.localStorage.getItem("braindance.passkeys"))

            store.write(StoredSession("user", null, "a", 1_800_000_000, passkeyIds = listOf("p1")))
            store.clear()

            assertNull(window.localStorage.getItem("braindance.passkeys"))
            assertNull(window.localStorage.getItem("braindance.signedIn"))
            assertNull(BrowserTokenStore().read())
        }

    @Test
    fun idsLeftBehindWithoutTheSignedInFlagAreRemoved() =
        runTest {
            window.localStorage.setItem("braindance.passkeys", """{"u":"user","ids":["p1"]}""")

            assertNull(BrowserTokenStore().read())

            assertNull(window.localStorage.getItem("braindance.passkeys"), "signed out in another tab")
        }

    @Test
    fun anotherUserSigningInReplacesTheIds() =
        runTest {
            val store = BrowserTokenStore()
            store.write(StoredSession("user", null, "a", 1_800_000_000, passkeyIds = listOf("p1")))

            store.write(StoredSession("other", null, "a", 1_800_000_000))

            assertNull(window.localStorage.getItem("braindance.passkeys"))
            assertEquals(emptyList(), BrowserTokenStore().read()?.passkeyIds)
        }

    @Test
    fun aSignInWithNoIdsKeepsTheSameAccountsHintsAndAnUpdateThatCarriesThemKeepsThem() =
        runTest {
            window.localStorage.setItem("braindance.passkeys", """{"u":"bob","ids":["p1"]}""")
            val store = BrowserTokenStore()

            store.write(StoredSession("bob", null, "a", 1_800_000_000))
            assertEquals("""{"u":"bob","ids":["p1"]}""", window.localStorage.getItem("braindance.passkeys"))

            // The session manager hands the store the IDs it knows, which after such a sign-in are the kept ones.
            store.update(StoredSession("bob", null, "b", 1_800_000_000, passkeyIds = listOf("p1")))
            assertEquals(listOf("p1"), BrowserTokenStore().read()?.passkeyIds)
        }

    @Test
    fun aSignInWithNoIdsForAnotherAccountDropsTheHintsOfTheFirst() =
        runTest {
            window.localStorage.setItem("braindance.passkeys", """{"u":"bob","ids":["p1"]}""")
            val store = BrowserTokenStore()

            store.write(StoredSession("ann", null, "a", 1_800_000_000))
            store.update(StoredSession("ann", null, "b", 1_800_000_000))

            assertNull(window.localStorage.getItem("braindance.passkeys"))
        }

    @Test
    fun aSignOutMarkerIsARecordNotASessionAndOnlyASignInOrItsOwnClearingRemovesIt() =
        runTest {
            val store = BrowserTokenStore()
            store.write(unconfirmedRevoke(null, 1_800_000_000))

            assertEquals("1800000000", window.localStorage.getItem("braindance.signOutPending"))
            assertNull(window.localStorage.getItem("braindance.signedIn"), "no flag: nobody is signed in")
            val read = BrowserTokenStore().read()
            assertEquals(1_800_000_000L, read?.revokeSince)
            assertEquals("", read?.userId)

            store.clear()
            assertEquals("1800000000", window.localStorage.getItem("braindance.signOutPending"), "clear leaves it")

            store.write(StoredSession("user", null, "a", 1_800_000_000))
            assertNull(window.localStorage.getItem("braindance.signOutPending"), "a sign-in removes it")

            store.clear()
            store.write(unconfirmedRevoke(null, 1_800_000_000))
            store.clearPendingRevoke()
            assertNull(window.localStorage.getItem("braindance.signOutPending"))
            assertNull(BrowserTokenStore().read())
        }

    @Test
    fun aSignOutMarkerThatIsNotAPlainNumberIsIgnoredAndRemoved() =
        runTest {
            for (bad in listOf("", "-1", "1.5", "abc", "1".repeat(40), "<script>")) {
                window.localStorage.setItem("braindance.signOutPending", bad)

                assertNull(BrowserTokenStore().read(), "ignored: ${bad.take(20)}")
                assertNull(window.localStorage.getItem("braindance.signOutPending"), "removed: ${bad.take(20)}")
            }
        }

    @Test
    fun aValueForAnotherUserIsIgnoredAndRemoved() =
        runTest {
            window.localStorage.setItem("braindance.signedIn", "user")
            window.localStorage.setItem("braindance.passkeys", """{"u":"someone-else","ids":["p1"]}""")

            assertEquals(emptyList(), BrowserTokenStore().read()?.passkeyIds)
            assertNull(window.localStorage.getItem("braindance.passkeys"), "cleared, not just skipped")
        }

    @Test
    fun malformedOrOversizedValuesAreIgnoredAndRemovedWithoutCrashing() =
        runTest {
            window.localStorage.setItem("braindance.signedIn", "user")
            listOf(
                "not json",
                "[]",
                """{"u":"user"}""",
                """{"u":"user","ids":"p1"}""",
                """{"u":"user","ids":[1,2]}""",
                """{"u":"user","ids":["${"x".repeat(5_000)}"]}""",
            ).forEach { bad ->
                window.localStorage.setItem("braindance.passkeys", bad)

                assertEquals(emptyList(), BrowserTokenStore().read()?.passkeyIds, "ignored: ${bad.take(40)}")
                assertNull(window.localStorage.getItem("braindance.passkeys"), "removed: ${bad.take(40)}")
            }
        }

    @Test
    fun storedIdsAreCheckedAndCapped() =
        runTest {
            window.localStorage.setItem("braindance.signedIn", "user")
            val many = (1..25).joinToString(",") { "\"p$it\"" }
            window.localStorage.setItem("braindance.passkeys", """{"u":"user","ids":[$many,"bad id"]}""")

            val ids = BrowserTokenStore().read()?.passkeyIds.orEmpty()

            assertEquals(20, ids.size)
            assertEquals("p6", ids.first())
            assertEquals("p25", ids.last())
        }

    @Test
    fun theLockRunsItsBlock() =
        runTest {
            assertEquals(42, BrowserRefreshLock().withLock { 42 })
        }

    // One account per browser (D24): the shared flag is read fresh, and a page writes it only for its own account.

    @Test
    fun theSharedAccountIsReadFreshFromTheFlagWhateverThePageRemembers() =
        runTest {
            val store = BrowserTokenStore()
            assertEquals(SharedAccount.None, store.sharedAccount())

            store.write(StoredSession("ann", null, "a", 1_800_000_000))
            assertEquals("ann", (store.sharedAccount() as SharedAccount.Named).userId)

            // Another tab signs in as bob: this page's memory still says ann, and the flag is what counts.
            window.localStorage.setItem("braindance.signedIn", "bob")
            assertEquals("bob", (store.sharedAccount() as SharedAccount.Named).userId)

            window.localStorage.removeItem("braindance.signedIn")
            assertEquals(SharedAccount.None, store.sharedAccount())
        }

    @Test
    fun updatingASessionNeverChangesWhichAccountTheFlagNames() =
        runTest {
            val store = BrowserTokenStore()
            store.write(StoredSession("ann", null, "a", 1_800_000_000))
            window.localStorage.setItem("braindance.signedIn", "bob")

            store.update(StoredSession("ann", null, "b", 1_800_000_000, label = "Ann", passkeyIds = listOf("p1")))

            assertEquals("bob", window.localStorage.getItem("braindance.signedIn"), "the flag stays bob's")
            assertNull(window.localStorage.getItem("braindance.passkeys"), "and ann's passkey IDs are not written")
            assertEquals("b", store.read()?.accessToken, "this page still holds its own token")
        }

    @Test
    fun updatingASessionOfTheAccountTheFlagNamesKeepsItsPasskeyIds() =
        runTest {
            val store = BrowserTokenStore()
            store.write(StoredSession("ann", null, "a", 1_800_000_000))

            store.update(StoredSession("ann", null, "b", 1_800_000_000, passkeyIds = listOf("p1")))

            assertEquals("ann", window.localStorage.getItem("braindance.signedIn"))
            assertEquals("""{"u":"ann","ids":["p1"]}""", window.localStorage.getItem("braindance.passkeys"))
        }

    @Test
    fun clearingForAnAccountLeavesAnotherAccountsFlagAlone() =
        runTest {
            val store = BrowserTokenStore()
            store.write(StoredSession("ann", null, "a", 1_800_000_000))
            window.localStorage.setItem("braindance.signedIn", "bob")
            window.localStorage.setItem("braindance.passkeys", """{"u":"bob","ids":["p9"]}""")

            store.clearIfAccount("ann")

            assertEquals("bob", window.localStorage.getItem("braindance.signedIn"))
            assertEquals("""{"u":"bob","ids":["p9"]}""", window.localStorage.getItem("braindance.passkeys"))
            assertNull(store.read()?.accessToken, "this page forgot its own session")

            store.clearIfAccount("bob")
            assertNull(window.localStorage.getItem("braindance.signedIn"))
            assertNull(window.localStorage.getItem("braindance.passkeys"))
        }

    @Test
    fun aSignInThatBringsNoIdsKeepsTheOnesRememberedForTheSameAccount() =
        runTest {
            window.localStorage.setItem("braindance.signedIn", "bob")
            window.localStorage.setItem("braindance.passkeys", """{"u":"bob","ids":["p1"]}""")

            BrowserTokenStore().write(StoredSession("bob", null, null, 0))

            assertEquals("""{"u":"bob","ids":["p1"]}""", window.localStorage.getItem("braindance.passkeys"))
        }

    @Test
    fun aSignInThatBringsNoIdsDropsTheOnesOfAnotherAccount() =
        runTest {
            window.localStorage.setItem("braindance.passkeys", """{"u":"ann","ids":["p1"]}""")

            BrowserTokenStore().write(StoredSession("bob", null, null, 0))

            assertNull(window.localStorage.getItem("braindance.passkeys"))
        }
}
