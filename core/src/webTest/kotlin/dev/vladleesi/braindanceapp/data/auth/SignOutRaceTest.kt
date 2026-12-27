// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.browser.window
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

/**
 * Pages of one browser over the real storage and the real Web Lock: a revoke that another tab has on the wire holds
 * the cross-tab lock, so a sign-in in a third tab waits for it, and the revoke's answer, which clears the refresh
 * cookie, cannot clear the cookie the sign-in sets.
 */
class SignOutRaceTest {
    private val dispatcher = StandardTestDispatcher()
    private val browser = Browser(dispatcher)

    @AfterTest
    fun cleanUp() {
        window.localStorage.clear()
    }

    /** Web Locks answer on the browser's own clock, which the test scheduler does not drive, so this lets it run. */
    private suspend fun TestScope.letTheBrowserRun() {
        repeat(10) {
            runCurrent()
            withContext(Dispatchers.Default) { delay(10) }
        }
        runCurrent()
    }

    private fun page(name: String) = browser.tab(name, store = BrowserTokenStore(), lock = BrowserRefreshLock())

    @Test
    fun aSignInInAnotherTabWaitsForARevokeOnTheWireSoTheNewCookieSurvives() =
        runTest(dispatcher) {
            val one = page("one")
            one.repository.passwordSignIn("ann@example.test", "a long password")
            browser.logoutFails = true
            one.repository.signOut()
            advanceUntilIdle()
            assertNotNull(window.localStorage.getItem("braindance.signOutPending"), "the marker stays after a 503")
            browser.logoutFails = false
            browser.order.clear()

            // A second tab restores, and its revoke is on the wire for 3 seconds: the backend is slow.
            browser.logoutDelay = 3.seconds
            val two = page("two")
            two.manager.restore()
            letTheBrowserRun()
            // A third tab signs in meanwhile.
            val three = page("three")
            val signingIn = async { three.repository.passwordSignIn("ann@example.test", "a long password") }
            letTheBrowserRun()
            advanceUntilIdle()
            letTheBrowserRun()

            assertEquals(AuthResult.Success(SignInStep.Done(newUser = false)), signingIn.await())
            assertEquals("sign-in", browser.order.last(), "no logout was answered after the sign-in: ${browser.order}")
            assertEquals("ann", browser.cookieUser, "the late answer did not clear the new sign-in's cookie")
            assertEquals(AuthState.SignedIn("ann"), three.manager.state.value)
            assertNull(window.localStorage.getItem("braindance.signOutPending"))
        }
}
