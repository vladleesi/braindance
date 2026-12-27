// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A person who taps Sign out on Android or iOS is signed out even when the device's store cannot remove the session (a
 * Keychain that is locked, a failing disk): the call does not throw, the session ends in memory, and the revoke goes to
 * the backend. The record of the revoke replaces the session where the store can keep it, so a restart stays signed
 * out.
 */
class SignOutStoreFailureTest {
    private val dispatcher = StandardTestDispatcher()
    private val browser = Browser(dispatcher).also { it.refreshTokens = true }
    private val store = ClearFailingStore()

    private suspend fun signedInTab(): Tab {
        val tab = browser.tab("one", store = store)
        assertEquals(
            AuthResult.Success(SignInStep.Done(newUser = false)),
            tab.repository.passwordSignIn("ann@example.test", "a long password"),
        )
        return tab
    }

    @Test
    fun aStoreThatCannotClearTheSessionStillSignsOutAndTheRecordKeepsTheNextStartSignedOut() =
        runTest(dispatcher) {
            val tab = signedInTab()
            browser.logoutFails = true
            store.failClears = true

            tab.repository.signOut()
            runCurrent()

            assertEquals(AuthState.SignedOut, tab.manager.state.value, "the session ended in memory")
            assertNull(tab.manager.accessToken(), "and hands out no token")
            assertEquals(1, browser.requests("v1/auth/logout").size, "the revoke was started")
            assertNotNull(store.session?.revokeSince, "the record replaced the session the store could not remove")
            val restarted = browser.tab("two", store = store)
            restarted.manager.restore()
            assertEquals(AuthState.SignedOut, restarted.manager.state.value, "a restart stays signed out")
        }

    @Test
    fun theRevokeOfASignOutWhoseClearFailedLandsAndTheRecordGoes() =
        runTest(dispatcher) {
            val tab = signedInTab()
            store.failClears = true

            tab.repository.signOut()
            advanceUntilIdle()

            assertEquals(AuthState.SignedOut, tab.manager.state.value)
            assertEquals(1, browser.logoutsAnswered)
            assertTrue("refresh-1" in browser.logoutBodies.single().orEmpty(), "with the token the session had")
            assertNull(store.session, "the record went when the backend answered")
        }

    @Test
    fun aStoreThatKeepsNothingStillEndsTheSessionAndRevokesWhileTheAppRuns() =
        runTest(dispatcher) {
            val tab = signedInTab()
            store.failClears = true
            store.failWrites = true

            tab.repository.signOut()
            advanceUntilIdle()

            assertEquals(AuthState.SignedOut, tab.manager.state.value)
            assertEquals(1, browser.logoutsAnswered, "the revoke still went out")
            assertTrue("refresh-1" in browser.logoutBodies.single().orEmpty(), "with the token the session had")
        }

    @Test
    fun aSignOutWhoseCallerIsCancelledWhileTheRecordIsWrittenStillSendsTheRevoke() =
        runTest(dispatcher) {
            val tab = signedInTab()
            val slowDisk = CompletableDeferred<Unit>()
            store.holdRecordWrites = slowDisk
            // The Security page leaves as soon as the session ends, which cancels the scope the sign-out runs in.
            val page = launch { tab.manager.signOut() }
            runCurrent()
            assertEquals(
                AuthState.SignedOut,
                tab.manager.state.value,
                "the session ended before the record was written",
            )

            page.cancel()
            slowDisk.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, browser.requests("v1/auth/logout").size, "the revoke still went out")
            assertTrue("refresh-1" in browser.logoutBodies.single().orEmpty(), "with the token the session had")
        }
}
