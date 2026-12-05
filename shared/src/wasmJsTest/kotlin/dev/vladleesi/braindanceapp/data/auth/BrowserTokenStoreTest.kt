// SPDX-License-Identifier: MPL-2.0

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
    fun theLockRunsItsBlock() =
        runTest {
            assertEquals(42, BrowserRefreshLock().withLock { 42 })
        }
}
