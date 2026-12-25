// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/** A store that can be made to fail, as a Keychain does before the first unlock or a full disk does. */
private class FlakyStore(
    private val inner: MemoryTokenStore = MemoryTokenStore(),
) : TokenStore {
    var failReads: Throwable? = null
    var failClears: Throwable? = null
    val session get() = inner.session

    override suspend fun read(): StoredSession? {
        failReads?.let { throw it }
        return inner.read()
    }

    override suspend fun write(session: StoredSession) = inner.write(session)

    override suspend fun clear() = inner.clear()

    override suspend fun clearPendingRevoke() {
        failClears?.let { throw it }
        inner.clearPendingRevoke()
    }
}

/**
 * A sign-out the backend has not confirmed stays a record on the device, which is no session: a reload or a restart
 * stays signed out, tries the revoke again before it restores anything, and a browser never takes its cookie for a
 * session. The record goes when the backend answers or says the session is over, when 30 days have passed, or when
 * someone signs in.
 */
class SignOutPendingTest {
    private val dispatcher = StandardTestDispatcher()
    private val browser = Browser(dispatcher)

    private suspend fun signIn(tab: Tab) {
        val done = tab.repository.passwordSignIn("ann@example.test", "a long password")
        assertEquals(AuthResult.Success(SignInStep.Done(newUser = false)), done)
    }

    @Test
    fun aSignOutTheBackendNeverHeardStaysSignedOutAfterAReloadAndNothingAdoptsTheCookie() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one)
            browser.logoutFails = true
            one.repository.signOut()
            advanceUntilIdle()
            assertNotNull(browser.pendingSince, "the marker is kept")

            // The page reloads while the backend is still down.
            val two = browser.tab("two")
            two.manager.restore()
            advanceUntilIdle()

            assertEquals(AuthState.SignedOut, two.manager.state.value)
            assertFalse(two.manager.adoptCookieSession(), "the cookie is no session while the sign-out is pending")
            assertTrue(browser.requests("v1/auth/refresh").isEmpty(), "nothing refreshes")
            assertEquals("ann", browser.cookieUser, "the backend still holds the session until the revoke lands")
        }

    @Test
    fun aFailedRevokeIsTriedAgainOnTheNextStartBeforeAnythingIsRestored() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one)
            browser.logoutFails = true
            one.repository.signOut()
            advanceUntilIdle()
            val before = browser.requests("v1/auth/logout").size
            browser.logoutFails = false

            val two = browser.tab("two")
            two.manager.restore()
            runCurrent()

            assertEquals(before + 1, browser.requests("v1/auth/logout").size, "tried at the start")
            assertTrue(browser.requests("v1/auth/refresh").isEmpty())
            advanceUntilIdle()
            assertNull(browser.pendingSince, "answered, so the marker is gone")
            assertNull(browser.cookieUser)
        }

    @Test
    fun anAnswerOrASessionTheBackendDoesNotKnowClearsTheMarkerAtOnce() =
        runTest(dispatcher) {
            for (status in listOf(null, HttpStatusCode.Unauthorized, HttpStatusCode.NotFound)) {
                val own = Browser(dispatcher)
                own.logoutStatus = status
                val tab = own.tab("one")
                tab.repository.passwordSignIn("ann@example.test", "a long password")

                tab.repository.signOut()
                advanceUntilIdle()

                assertNull(own.pendingSince, "$status: the marker is cleared")
                assertEquals(1, own.requests("v1/auth/logout").size, "$status: no second attempt")
            }
        }

    @Test
    fun aRevokeThatNeverLandsIsDroppedWhenTheSessionWouldHaveExpired() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one)
            browser.logoutFails = true
            one.repository.signOut()
            advanceUntilIdle()
            val before = browser.requests("v1/auth/logout").size
            browser.clock.now = browser.clock.now + 31.days

            browser.tab("two").manager.restore()
            advanceUntilIdle()

            assertNull(browser.pendingSince, "dropped")
            assertEquals(before, browser.requests("v1/auth/logout").size, "and not sent")
        }

    @Test
    fun aNewSignInWhileARevokeIsPendingClearsTheMarkerAndTheOldRevokeStopsInABrowser() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one)
            browser.logoutFails = true
            one.repository.signOut()
            runCurrent()
            browser.logoutFails = false

            signIn(one)
            advanceUntilIdle()

            assertEquals(AuthState.SignedIn("ann"), one.manager.state.value)
            assertNull(browser.pendingSince)
            assertNull(browser.markerSeenBySignIns.last(), "the marker was gone before the sign-in request left")
            assertEquals(1, browser.requests("v1/auth/logout").size, "the old cookie's revoke is not sent again")
            assertEquals("ann", browser.cookieUser, "so it cannot end the new session")
        }

    @Test
    fun aSecondTabThatSignsInDuringAPendingRevokeEndsItAndIsNotBlocked() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one)
            browser.logoutFails = true
            one.repository.signOut()
            runCurrent()
            browser.logoutFails = false

            val two = browser.tab("two")
            two.manager.restore()
            runCurrent()
            assertEquals(AuthState.SignedOut, two.manager.state.value, "a second tab honours the marker")
            signIn(two)
            advanceUntilIdle()

            assertEquals(AuthState.SignedIn("ann"), two.manager.state.value)
            assertNull(browser.pendingSince)
            assertEquals("ann", browser.flag)
        }

    @Test
    fun anAppKeepsThePendingTokenAcrossANewSignInAndRevokesItWithTheOldTokenOnly() =
        runTest(dispatcher) {
            browser.refreshTokens = true
            val tab = browser.tab("one", store = MemoryTokenStore())
            signIn(tab)
            browser.logoutFails = true
            tab.repository.signOut()
            runCurrent()
            browser.logoutFails = false

            signIn(tab)
            advanceUntilIdle()

            assertEquals(AuthState.SignedIn("ann"), tab.manager.state.value, "the new session is untouched")
            val last = browser.logoutBodies.last().orEmpty()
            assertTrue("refresh-1" in last && "refresh-3" !in last, "the old token only: $last")
            assertEquals(1, browser.logoutsAnswered)
        }

    @Test
    fun afterAnAppRestartTheRevokeIsTriedBeforeRestoringAndTheRecordIsNeverASession() =
        runTest(dispatcher) {
            browser.refreshTokens = true
            val store = MemoryTokenStore()
            val one = browser.tab("one", store = store)
            signIn(one)
            browser.logoutFails = true
            one.repository.signOut()
            advanceUntilIdle()
            assertNotNull(store.session?.revokeSince, "the record is kept with the token to revoke")
            browser.logoutFails = false

            val two = browser.tab("two", store = store)
            two.manager.restore()
            runCurrent()

            assertEquals(AuthState.SignedOut, two.manager.state.value, "the record is no session")
            assertTrue("refresh-1" in browser.logoutBodies.last().orEmpty(), "tried with the old token")
            advanceUntilIdle()
            assertNull(store.session, "answered, so the record is gone")
        }

    @Test
    fun aStoreThatFailsWhileTheRevokeRunsNeverEndsTheAppAndTheRecordIsTriedAgainLater() =
        runTest(dispatcher) {
            browser.refreshTokens = true
            val store = FlakyStore()
            val one = browser.tab("one", store = store)
            signIn(one)
            store.failReads = IllegalStateException("the keychain is locked")

            one.repository.signOut()
            runCurrent()

            assertEquals(0, browser.requests("v1/auth/logout").size, "nothing is sent while the record cannot be read")
            assertNotNull(store.session?.revokeSince, "the record is kept")

            // The store comes back, and the next attempt of the same run goes out.
            store.failReads = null
            advanceUntilIdle()
            assertEquals(1, browser.requests("v1/auth/logout").size, "tried again later")
            assertNull(store.session, "and cleared")
        }

    @Test
    fun aClearThatFailsAfterTheAnswerLeavesTheRecordForTheNextStart() =
        runTest(dispatcher) {
            browser.refreshTokens = true
            val store = FlakyStore()
            val one = browser.tab("one", store = store)
            signIn(one)
            store.failClears = IllegalStateException("the disk is full")

            one.repository.signOut()
            advanceUntilIdle()

            assertEquals(AuthState.SignedOut, one.manager.state.value)
            assertNotNull(store.session?.revokeSince, "the answer came, the record could not be cleared, and stays")
            store.failClears = null

            browser.tab("two", store = store).manager.restore()
            advanceUntilIdle()
            assertNull(store.session, "cleared at the next start")
        }

    @Test
    fun aFailureNobodyCaughtIsLoggedAndDoesNotEndTheRevokeScope() =
        runTest(dispatcher) {
            browser.refreshTokens = true
            val store = FlakyStore()
            val one = browser.tab("one", store = store)
            signIn(one)
            // Not an exception: the guard of the store lets it through, which only the scope's own handler catches.
            store.failReads = AssertionError("a bug")

            one.repository.signOut()
            advanceUntilIdle()

            assertEquals(AuthState.SignedOut, one.manager.state.value, "the test and the app are still running")
        }

    @Test
    fun theExpiryOfAnOldRecordNeverClearsANewerSessionAfterAClockJump() =
        runTest(dispatcher) {
            browser.refreshTokens = true
            val store = FlakyStore()
            val tab = browser.tab("one", store = store)
            signIn(tab)
            browser.logoutFails = true
            tab.repository.signOut()
            runCurrent()
            signIn(tab)
            assertEquals(AuthState.SignedIn("ann"), tab.manager.state.value)
            browser.clock.now = browser.clock.now + 31.days

            advanceUntilIdle()

            assertEquals("ann", store.session?.userId, "the newer session is still stored")
            assertEquals(AuthState.SignedIn("ann"), tab.manager.state.value)
        }

    @Test
    fun aRefreshInATabWhoseAccountSignedOutInAnotherTabSendsNothingAndEndsThatTab() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one)
            val two = browser.tab("two")
            two.manager.restore()
            runCurrent()
            browser.logoutFails = true
            two.repository.signOut()
            advanceUntilIdle()
            browser.clock.now = browser.clock.now + 20.minutes

            assertNull(one.manager.accessToken(), "no token: the other tab signed out")

            assertTrue(browser.requests("v1/auth/refresh").isEmpty(), "the cookie, still valid, is not sent")
            assertEquals(AuthState.SignedOut, one.manager.state.value)
        }

    @Test
    fun everyAttemptOfTheRevokeRunsUnderTheCrossTabLockLikeASignIn() =
        runTest(dispatcher) {
            val lock = HeldLock()
            browser.heldLock = lock
            val one = browser.tab("one", lock = lock)
            signIn(one)
            browser.logoutFails = true

            one.repository.signOut()
            advanceUntilIdle()

            assertEquals(4, browser.heldAtLogout.size, "every attempt")
            assertTrue(
                browser.heldAtLogout.all { it },
                "was sent while the cross-tab lock was held: ${browser.heldAtLogout}",
            )
        }
}
