// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.testing.TEST_SIGN_UP_KEY
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.time.Duration.Companion.minutes

/**
 * One account per browser and no token handover (D23 and D24): two tabs of one browser share a flag, a cookie and a
 * lock, and a tab never sends a request that would complete a sign-in or end a session for another account.
 */
class SessionGuardTest {
    private val dispatcher = StandardTestDispatcher()
    private val browser = Browser(dispatcher)

    private suspend fun signIn(
        tab: Tab,
        who: String,
    ) {
        val done = tab.repository.passwordSignIn("$who@example.test", "a long password")
        assertEquals(AuthResult.Success(SignInStep.Done(newUser = false)), done)
        tab.events.clear()
    }

    private fun expire() {
        browser.clock.now = browser.clock.now + 15.minutes
    }

    private suspend fun Tab.status(path: String = "v1/me/library"): Int =
        try {
            client.get(path).status.value
        } catch (error: ResponseException) {
            error.response.status.value
        }

    private fun Browser.tokensOf(who: String) = log.filter { it.authorization?.contains("tok-$who-") == true }

    // T1, T2, T3: a refresh that the cookie answers for another account

    @Test
    fun aRefreshTheCookieAnswersForAnotherAccountHandsItsTokenToNobody() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")
            expire()
            // The flag still names ann, as when a provider sign-in finished in another window: the refresh is sent.
            browser.cookieUser = "bob"
            val gate = CompletableDeferred<Unit>()
            browser.holdRefresh = gate
            val sender = async { one.status() }
            val waiter = async { one.status() }
            runCurrent()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf(401, 401), listOf(sender.await(), waiter.await()))
            assertTrue(browser.requests("v1/me/library").all { it.authorization == null }, "no token went out")
            assertTrue(browser.tokensOf("bob").isEmpty(), "bob's token went to nobody")
            assertEquals(1, browser.requests("v1/auth/refresh").size, "one refresh served both callers")
            assertEquals(AuthState.SignedOut, one.manager.state.value)
            assertEquals("bob", browser.flag, "the flag follows the cookie")
            assertNull(one.store.read()?.accessToken, "the store's memory holds no token of bob either")
            assertEquals(
                listOf("ended while ${AuthState.SignedIn("ann")}", "replaced while ${AuthState.SignedIn("ann")}"),
                one.events,
                "the listeners ran once each, before the new state was published",
            )
        }

    // T6: the other tab got there first

    @Test
    fun aFlagThatNamesAnotherAccountStopsTheRefreshBeforeItIsSent() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")
            expire()
            browser.flag = "bob"
            browser.cookieUser = "bob"

            assertEquals(401, one.status())

            assertTrue(browser.requests("v1/auth/refresh").isEmpty(), "the cookie of bob was not sent as ann's")
            assertTrue(browser.log.none { it.authorization != null && it.path.startsWith("v1/me") && it.tab == "one" })
            assertEquals(AuthState.SignedOut, one.manager.state.value)
            assertEquals("bob", browser.flag)
            assertEquals(1, one.events.count { it.startsWith("replaced") })
        }

    // T6 and A3: the flag is read inside the lock, after waiting for it

    @Test
    fun aFlagChangedWhileWaitingForTheLockStopsTheRefresh() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")
            expire()
            val held = CompletableDeferred<Unit>()
            launch { browser.lock.withLock { held.await() } }
            runCurrent()
            val request = async { one.status() }
            runCurrent()

            // Another tab signs in as bob while this refresh waits for the lock.
            browser.flag = "bob"
            browser.cookieUser = "bob"
            held.complete(Unit)
            advanceUntilIdle()

            assertEquals(401, request.await())
            assertTrue(browser.requests("v1/auth/refresh").isEmpty(), "bob's cookie was not sent as ann's")
            assertEquals(1, one.events.count { it.startsWith("replaced") })
        }

    @Test
    fun aFlagChangedWhileACompletionWaitsForTheLockStopsIt() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            val held = CompletableDeferred<Unit>()
            launch { browser.lock.withLock { held.await() } }
            runCurrent()
            val result = async { one.repository.passwordSignIn("ann@example.test", "a long password") }
            runCurrent()

            browser.flag = "bob"
            held.complete(Unit)
            advanceUntilIdle()

            assertEquals(AuthResult.Failure(AuthProblem.AccountChanged), result.await())
            assertTrue(browser.requests("v1/auth/password").isEmpty(), "the check was made inside the lock")
            assertEquals("bob", browser.flag)
        }

    // T1: the key is taken before attestation

    @Test
    fun aRequestThatWaitedForAttestationNeverCarriesTheTokenOfAnAccountThatSignedInMeanwhile() =
        runTest(dispatcher) {
            var armed = false
            val gate = CompletableDeferred<Unit>()
            val one =
                browser.tab(
                    "one",
                    attestation =
                        ClientAttestation {
                            if (armed) {
                                armed = false
                                gate.await()
                            }
                            null
                        },
                )
            signIn(one, "ann")
            armed = true
            val request = async { one.status() }
            runCurrent()

            one.repository.signOut()
            signIn(one, "bob")
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(401, request.await())
            assertTrue(browser.tokensOf("bob").isEmpty(), "the request began under ann, so bob's token is not its")
            assertTrue(browser.tokensOf("ann").isEmpty())
        }

    // T4: a 401 refreshes only within its own session

    @Test
    fun aRejectedTokenOfAnEarlierSessionIsNotRefreshedForTheNextAccount() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")
            val gate = CompletableDeferred<Unit>()
            browser.holdMe = gate
            val request = async { one.status() }
            runCurrent()

            one.repository.signOut()
            signIn(one, "bob")
            browser.meRefusesAll = true
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(401, request.await())
            assertEquals(1, browser.requests("v1/me/library").size, "the request was not sent again")
            assertTrue(browser.requests("v1/auth/refresh").isEmpty(), "and nothing was refreshed")
            assertTrue(browser.tokensOf("bob").isEmpty())
        }

    // T5: a caller that waited gets no token of a session that began or ended meanwhile

    @Test
    fun aCallerThatWaitedForARefreshGetsNothingOnceTheSessionWasDropped() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")
            expire()
            val gate = CompletableDeferred<Unit>()
            browser.holdRefresh = gate
            val first = async { one.status() }
            val second = async { one.status() }
            runCurrent()

            one.manager.dropFromMemory()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf(401, 401), listOf(first.await(), second.await()))
            assertTrue(browser.requests("v1/me/library").all { it.authorization == null })
        }

    // A3, A4: nothing that completes a sign-in is sent while another tab holds an account

    private suspend fun assertFollows(
        tab: Tab,
        result: AuthResult<*>,
        route: String,
    ) {
        assertEquals(AuthResult.Failure(AuthProblem.AccountChanged), result)
        assertTrue(browser.requests(route, tab.name).isEmpty(), "nothing was sent to $route")
        assertEquals(1, tab.events.count { it.startsWith("replaced") }, "the page was told to follow, once")
        assertTrue(tab.manager.state.value !is AuthState.SignedIn, "and it holds no session of its own")
    }

    @Test
    fun noCompletionOfASignInIsSentWhileTheFlagNamesAnAccount() =
        runTest(dispatcher) {
            browser.flag = "bob"
            val one = browser.tab("one")

            assertFollows(one, one.repository.passwordSignIn("ann@example.test", "pw"), "v1/auth/password")
            one.events.clear()
            assertFollows(
                one,
                one.repository.emailVerify("ann@example.test", "123456", TEST_SIGN_UP_KEY),
                "v1/auth/email/verify",
            )
            one.events.clear()
            assertFollows(one, one.repository.verifyAuthenticatorCode(null, "123456"), "v1/auth/mfa/verify")
            one.events.clear()
            assertFollows(one, one.repository.verifyRecoveryCode(null, "abcd-efgh"), "v1/auth/mfa/verify")
            assertEquals("bob", browser.flag)
        }

    @Test
    fun noProviderPageAndNoPasskeyPromptOpensWhileTheFlagNamesAnAccount() =
        runTest(dispatcher) {
            browser.flag = "bob"
            val one = browser.tab("one")
            var prompts = 0
            val assert: suspend (String) -> String = {
                prompts += 1
                "{}"
            }

            assertFollows(
                one,
                one.repository.webSignInUrl(NativeProvider.Google, "https://app.example.test/"),
                "v1/auth/google/start",
            )
            one.events.clear()
            assertFollows(one, one.repository.passkeySignIn(assert), "v1/auth/passkey/options")
            one.events.clear()
            assertFollows(one, one.repository.verifyPasskey(null, assert), "v1/auth/mfa/passkey/options")
            assertEquals(0, prompts, "no passkey prompt opened")
        }

    // A8: two tabs at the same moment

    @Test
    fun twoTabsThatSignInAtTheSameMomentSendOneCompletionAndEndWithOneAccount() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            val two = browser.tab("two")

            val first = async { one.repository.passwordSignIn("ann@example.test", "pw") }
            val second = async { two.repository.passwordSignIn("bob@example.test", "pw") }
            advanceUntilIdle()

            assertEquals(1, browser.requests("v1/auth/password").size, "exactly one completion was sent")
            val results = listOf(first.await(), second.await())
            assertEquals(1, results.count { it is AuthResult.Success })
            assertEquals(AuthResult.Failure(AuthProblem.AccountChanged), results.single { it is AuthResult.Failure })
            assertEquals(browser.cookieUser, browser.flag)
            val loser = if (results[0] is AuthResult.Failure) one else two
            assertEquals(1, loser.events.count { it.startsWith("replaced") })
        }

    // A6: sign-out

    @Test
    fun signOutSendsLogoutOnlyWhenTheFlagNamesThisPagesAccount() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")
            one.repository.signOut()
            advanceUntilIdle()
            assertEquals(1, browser.requests("v1/auth/logout").size)
            assertNull(browser.flag)
            assertEquals(AuthState.SignedOut, one.manager.state.value)

            signIn(one, "ann")
            browser.flag = "bob"
            browser.cookieUser = "bob"
            one.repository.signOut()
            advanceUntilIdle()
            assertEquals(1, browser.requests("v1/auth/logout").size, "bob's cookie is not ended by a page showing ann")
            assertEquals("bob", browser.flag)
            assertEquals(1, one.events.count { it.startsWith("replaced") })
        }

    @Test
    fun signOutWithTheFlagGoneForgetsLocallyAndSendsNothing() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")
            browser.flag = null

            one.repository.signOut()

            assertTrue(browser.requests("v1/auth/logout").isEmpty())
            assertEquals(AuthState.SignedOut, one.manager.state.value)
        }

    // A7

    @Test
    fun signOutEverywhereAndDeleteSendNothingWhileTheFlagNamesAnotherAccount() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")
            browser.flag = "bob"

            assertEquals(AuthResult.Failure(AuthProblem.AccountChanged), one.repository.signOutEverywhere())
            assertEquals(AuthResult.Failure(AuthProblem.AccountChanged), one.repository.deleteAccount())

            assertTrue(browser.requests("v1/auth/logout-all").isEmpty())
            assertTrue(browser.requests("v1/me").isEmpty())
            assertEquals("bob", browser.flag)
        }

    @Test
    fun signOutEverywhereClearsTheFlagOnlyWhileItNamesThisAccount() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")

            assertIs<AuthResult.Success<Unit>>(one.repository.signOutEverywhere())

            assertEquals(1, browser.requests("v1/auth/logout-all").size)
            assertNull(browser.flag)
            assertEquals(AuthState.SignedOut, one.manager.state.value)
        }

    // A9, T7

    @Test
    fun aPageOfOneAccountNeverWritesTheFlagOfAnother() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")
            browser.flag = "bob"
            (one.store as SharedFlagStore).writes.clear()

            one.manager.rememberLabel("ann", "Ann")
            one.manager.updateDevicePasskeys("ann") { listOf("passkey-1") }

            assertTrue(
                (one.store as SharedFlagStore).writes.isEmpty(),
                "nothing was written: ${(one.store as SharedFlagStore).writes}",
            )
            assertEquals("bob", browser.flag)

            browser.flag = "ann"
            one.manager.rememberLabel("ann", "Ann")
            assertEquals(listOf("update ann"), (one.store as SharedFlagStore).writes)
        }

    @Test
    fun aLateEndingOfAnotherAccountsSessionEndsNothing() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "bob")

            one.manager.endSessionOf("ann")

            assertEquals(AuthState.SignedIn("bob"), one.manager.state.value)
            assertEquals("bob", browser.flag)

            one.manager.endSessionOf("bob")
            assertEquals(AuthState.SignedOut, one.manager.state.value)
            assertNull(browser.flag)
        }

    @Test
    fun aPageThatEndsItsSessionNeverClearsTheFlagOfAccountThatSignedInAfter() =
        runTest(dispatcher) {
            val one = browser.tab("one")
            signIn(one, "ann")
            browser.flag = "bob"

            one.manager.endSessionOf("ann")

            assertEquals(AuthState.SignedOut, one.manager.state.value)
            assertEquals("bob", browser.flag, "the flag that bob wrote stays")
        }
}
