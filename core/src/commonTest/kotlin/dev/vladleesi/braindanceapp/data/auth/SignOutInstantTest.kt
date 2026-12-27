// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Signing out ends the session on this device at once, and the backend is told in the background: no view waits for
 * the network, a screen that goes away does not take the revoke with it, and a sign-in that follows starts after the
 * revoke ended, since its answer clears a browser's refresh cookie.
 */
class SignOutInstantTest {
    private val dispatcher = StandardTestDispatcher()
    private val browser = Browser(dispatcher)

    private suspend fun signIn(tab: Tab) {
        val done = tab.repository.passwordSignIn("ann@example.test", "a long password")
        assertEquals(AuthResult.Success(SignInStep.Done(newUser = false)), done)
    }

    @Test
    fun theViewsAreSignedOutBeforeTheBackendAnswers() =
        runTest(dispatcher) {
            val tab = browser.tab("one")
            signIn(tab)
            browser.holdLogout = CompletableDeferred()

            tab.repository.signOut()
            runCurrent()

            assertEquals(AuthState.SignedOut, tab.manager.state.value)
            assertNull(browser.flag)
            assertEquals(1, browser.requests("v1/auth/logout").size, "the revoke is on its way")
            assertEquals(0, browser.logoutsAnswered, "and the backend has not answered")

            browser.holdLogout?.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, browser.logoutsAnswered)
        }

    @Test
    fun theRevokeIsSentOnceWithTheTokenTheSessionHad() =
        runTest(dispatcher) {
            browser.refreshTokens = true
            val tab = browser.tab("one", store = MemoryTokenStore())
            signIn(tab)

            tab.repository.signOut()
            tab.repository.signOut()
            advanceUntilIdle()

            assertEquals(1, browser.logoutBodies.size, "a second sign-out of a signed-out device sends nothing")
            assertTrue("refresh-1" in browser.logoutBodies.single().orEmpty(), "${browser.logoutBodies}")
        }

    @Test
    fun aBackendThatFailsOrIsAwayLeavesTheDeviceSignedOutWithoutAnError() =
        runTest(dispatcher) {
            val tab = browser.tab("one")
            signIn(tab)
            browser.logoutFails = true

            tab.repository.signOut()
            advanceUntilIdle()

            assertEquals(AuthState.SignedOut, tab.manager.state.value)
            assertEquals(4, browser.requests("v1/auth/logout").size, "a few attempts, spaced, and then no more")
            assertEquals(0, browser.logoutsAnswered)
        }

    @Test
    fun aSignInThatStartsWhileTheRevokeIsPendingWaitsForItAndKeepsItsSession() =
        runTest(dispatcher) {
            val tab = browser.tab("one")
            signIn(tab)
            browser.holdLogout = CompletableDeferred()
            tab.repository.signOut()
            runCurrent()

            val again = async { tab.repository.passwordSignIn("ann@example.test", "a long password") }
            runCurrent()
            assertTrue(browser.requests("v1/auth/password").size == 1, "no second sign-in request leaves yet")

            browser.holdLogout?.complete(Unit)
            advanceUntilIdle()

            assertIs<AuthResult.Success<SignInStep>>(again.await())
            assertEquals(AuthState.SignedIn("ann"), tab.manager.state.value)
            assertEquals("ann", browser.cookieUser, "the revoke's answer did not clear the new sign-in's cookie")
        }

    @Test
    fun leavingTheScreenDoesNotCancelTheRevoke() =
        runTest(dispatcher) {
            val tab = browser.tab("one")
            signIn(tab)
            browser.holdLogout = CompletableDeferred()
            val screen = CoroutineScope(SupervisorJob() + dispatcher)
            screen.launch { tab.repository.signOut() }
            runCurrent()

            screen.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            browser.holdLogout?.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, browser.logoutsAnswered, "the revoke belongs to the app")
        }
}
