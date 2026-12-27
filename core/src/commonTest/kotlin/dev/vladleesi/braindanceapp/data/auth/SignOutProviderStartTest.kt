// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * A browser's provider sign-in follows the same rules as a sign-in made on the page. It waits for any revoke that is on
 * the wire in any tab, since that revoke's answer clears the refresh cookie, and it clears the marker of an unconfirmed
 * sign-out only once the backend has given a provider's address, so a start that failed leaves the sign-out as it was.
 */
class SignOutProviderStartTest {
    private val dispatcher = StandardTestDispatcher()
    private val browser = Browser(dispatcher)
    private val returnTo = "https://app.example.test/"

    private suspend fun TestScope.signedOutWithAnUnconfirmedRevoke(): Tab {
        val tab = browser.tab("one")
        assertEquals(
            AuthResult.Success(SignInStep.Done(newUser = false)),
            tab.repository.passwordSignIn("ann@example.test", "a long password"),
        )
        browser.logoutFails = true
        tab.repository.signOut()
        runCurrent()
        assertNotNull(browser.pendingSince, "the sign-out is not confirmed")
        return tab
    }

    @Test
    fun aProviderStartInAnotherTabWaitsForARevokeOnTheWireAndTheOldAnswerLeavesTheNewCookie() =
        runTest(dispatcher) {
            signedOutWithAnUnconfirmedRevoke()
            browser.logoutFails = false
            val hold = CompletableDeferred<Unit>()
            browser.holdLogout = hold
            // A page opened meanwhile sends the revoke again, and its answer is on the way.
            browser.tab("two").manager.restore()
            runCurrent()
            val onTheWire = browser.requests("v1/auth/logout").size

            val start = async { browser.tab("three").repository.webSignInUrl(NativeProvider.Google, returnTo) }
            runCurrent()

            assertFalse(start.isCompleted, "the start waits for the revoke that is on the wire")
            assertNotNull(browser.pendingSince, "and the marker stays until that revoke has answered")

            hold.complete(Unit)
            advanceUntilIdle()
            assertEquals(AuthResult.Success(Browser.PROVIDER_PAGE), start.await())
            assertNull(browser.pendingSince)
            // The provider's return sets the new session's cookie.
            browser.cookieUser = "bob"
            advanceUntilIdle()

            assertEquals(onTheWire, browser.requests("v1/auth/logout").size, "no revoke follows the start")
            assertEquals("bob", browser.cookieUser, "the old revoke's answer left the new cookie")
        }

    @Test
    fun aProviderStartThatFailsLeavesTheSignOutUnconfirmedAndTheOldCookieIsNeverAdopted() =
        runTest(dispatcher) {
            val one = signedOutWithAnUnconfirmedRevoke()
            browser.startFails = true

            val start = one.repository.webSignInUrl(NativeProvider.Google, returnTo)

            assertIs<AuthResult.Failure>(start)
            assertNotNull(browser.pendingSince, "a start that failed does not end the sign-out's record")

            // The backend comes back and a later page opens: it revokes the old cookie, and adopts nothing.
            browser.logoutFails = false
            val later = browser.tab("later")
            later.manager.restore()
            advanceUntilIdle()

            assertEquals(AuthResult.Success(false), later.repository.completeBrowserSignIn())
            assertEquals(AuthState.SignedOut, later.manager.state.value)
            assertNull(browser.cookieUser, "the old cookie was revoked")
            assertNull(browser.pendingSince)
        }

    @Test
    fun aProviderStartThatWorksEndsTheRecordOfTheEarlierSignOut() =
        runTest(dispatcher) {
            val one = signedOutWithAnUnconfirmedRevoke()

            val start = one.repository.webSignInUrl(NativeProvider.Google, returnTo)

            assertEquals(AuthResult.Success(Browser.PROVIDER_PAGE), start)
            assertNull(browser.pendingSince, "the new sign-in is coming, so the old revoke must not run after it")
        }
}
