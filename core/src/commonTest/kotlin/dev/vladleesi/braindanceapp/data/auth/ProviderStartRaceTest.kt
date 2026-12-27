// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The backend ends the session of the refresh cookie a provider's start carries. Two tabs of one browser must never
 * let one tab's start carry the cookie that the other tab's sign-in has just set, or the new session would end.
 */
class ProviderStartRaceTest {
    private val dispatcher = StandardTestDispatcher()
    private val browser = Browser(dispatcher)
    private val returnTo = "https://app.example.test/"

    @Test
    fun aStartOnTheWayHoldsTheLockSoAnotherTabsSignInWaitsAndItsSessionIsNeverEnded() =
        runTest(dispatcher) {
            val hold = CompletableDeferred<Unit>()
            browser.holdStart = hold
            val tabA = browser.tab("a")
            val tabB = browser.tab("b")

            val start = async { tabA.repository.webSignInUrl(NativeProvider.Google, returnTo) }
            runCurrent()
            assertEquals(1, browser.requests("v1/auth/google/start").size, "the start is on the way")
            val signIn = async { tabB.repository.passwordSignIn("bob@example.test", "a long password") }
            runCurrent()

            assertEquals(0, browser.requests("v1/auth/password").size, "the other tab's sign-in waits for the start")
            assertFalse(signIn.isCompleted)

            hold.complete(Unit)
            advanceUntilIdle()

            assertEquals(AuthResult.Success(Browser.PROVIDER_PAGE), start.await())
            assertEquals(AuthResult.Success(SignInStep.Done(newUser = false)), signIn.await())
            assertEquals(emptyList(), browser.endedByStart, "no start ended a session")
            assertEquals("bob", browser.cookieUser, "the new session's cookie stays")
            assertEquals("bob", assertIs<AuthState.SignedIn>(tabB.manager.state.value).userId)
        }

    @Test
    fun aStartThatWaitedForAnotherTabsSignInFollowsAndSendsNothing() =
        runTest(dispatcher) {
            val hold = CompletableDeferred<Unit>()
            browser.holdSignIn = hold
            val tabA = browser.tab("a")
            val tabB = browser.tab("b")

            val signIn = async { tabB.repository.passwordSignIn("bob@example.test", "a long password") }
            runCurrent()
            assertEquals(1, browser.requests("v1/auth/password").size, "the sign-in is on the way")
            val start = async { tabA.repository.webSignInUrl(NativeProvider.Google, returnTo) }
            runCurrent()

            assertFalse(start.isCompleted, "the start waits for the sign-in")
            assertEquals(0, browser.requests("v1/auth/google/start").size, "and sends nothing meanwhile")

            hold.complete(Unit)
            advanceUntilIdle()

            assertEquals(AuthResult.Success(SignInStep.Done(newUser = false)), signIn.await())
            assertEquals(AuthResult.Failure(AuthProblem.AccountChanged), start.await())
            assertEquals(0, browser.requests("v1/auth/google/start").size, "the start was never sent")
            assertEquals(emptyList(), browser.endedByStart)
            assertEquals("bob", browser.cookieUser, "the new session was not ended")
            assertTrue(tabA.events.any { it.startsWith("replaced") }, "the page follows the other tab's account")
        }
}
