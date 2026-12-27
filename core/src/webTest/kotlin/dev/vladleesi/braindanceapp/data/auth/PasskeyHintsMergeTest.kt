// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.browser.window
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * What the browser remembers about the passkeys of an account stays whole across the pages of one browser: a page
 * merges only what it changed, so another page's IDs survive its sign-in, its adoption of the cookie's session and its
 * token refresh, and removing the last ID still empties them.
 */
class PasskeyHintsMergeTest {
    private val dispatcher = StandardTestDispatcher()
    private val browser = Browser(dispatcher)

    @AfterTest
    fun cleanUp() {
        window.localStorage.clear()
    }

    private fun page(name: String) = browser.tab(name, store = BrowserTokenStore(), lock = BrowserRefreshLock())

    private fun hints() = window.localStorage.getItem("braindance.passkeys")

    @Test
    fun aPageThatAdoptsTheSameAccountsSessionKeepsTheHintsAnotherPageStored() =
        runTest(dispatcher) {
            val one = page("one")
            one.repository.passwordSignIn("bob@example.test", "a long password")
            one.manager.updateDevicePasskeys("bob") { listOf("p1") }
            assertEquals("""{"u":"bob","ids":["p1"]}""", hints())

            val two = page("two")
            two.manager.adoptCookieSession()
            two.manager.updateDevicePasskeys("bob") { it + "p2" }
            assertEquals("""{"u":"bob","ids":["p1","p2"]}""", hints())
        }

    @Test
    fun aPageRestoredFromTheFlagKeepsTheHintsAndAddsToThem() =
        runTest(dispatcher) {
            val one = page("one")
            one.repository.passwordSignIn("bob@example.test", "a long password")
            one.manager.updateDevicePasskeys("bob") { listOf("p1") }
            val two = page("two")
            two.manager.restore()
            two.manager.updateDevicePasskeys("bob") { it + "p2" }
            assertEquals("""{"u":"bob","ids":["p1","p2"]}""", hints())
        }

    @Test
    fun anotherAccountNeverInheritsTheHints() =
        runTest(dispatcher) {
            val one = page("one")
            one.repository.passwordSignIn("bob@example.test", "a long password")
            one.manager.updateDevicePasskeys("bob") { listOf("p1") }
            browser.cookieUser = "ann"
            val two = page("two")
            two.manager.adoptCookieSession()
            assertEquals(emptyList(), two.manager.devicePasskeyIds("ann"))
            assertNull(BrowserTokenStore().read()?.passkeyIds?.takeIf { it.isNotEmpty() })
            two.manager.updateDevicePasskeys("ann") { it + "q1" }
            assertEquals("""{"u":"ann","ids":["q1"]}""", hints())
        }

    @Test
    fun removingTheLastPasskeyEmptiesTheHints() =
        runTest(dispatcher) {
            val one = page("one")
            one.repository.passwordSignIn("bob@example.test", "a long password")
            one.manager.updateDevicePasskeys("bob") { listOf("p1") }
            one.manager.updateDevicePasskeys("bob") { it - "p1" }
            assertNull(hints())
        }

    @Test
    fun aTokenRefreshInAnotherPageOfTheSameAccountKeepsTheHints() =
        runTest(dispatcher) {
            val one = page("one")
            one.repository.passwordSignIn("bob@example.test", "a long password")
            val two = page("two")
            two.manager.restore()
            two.manager.accessToken()
            one.manager.updateDevicePasskeys("bob") { listOf("p1") }
            browser.clock.now = browser.clock.now + kotlin.time.Duration.parse("15m")
            two.manager.accessToken()
            assertEquals("""{"u":"bob","ids":["p1"]}""", hints())
        }
}
