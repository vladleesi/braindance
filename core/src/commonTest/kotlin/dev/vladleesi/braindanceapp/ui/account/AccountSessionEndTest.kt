// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AccountSnapshot
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.DeviceSession
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.IdentityProvider
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.library.FakeOutbox
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * When the Account page leaves because its session is gone, on every platform: signed out, another account signed in,
 * here or in another tab, or already signed out when the page opened. The real session and a fake outbox.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountSessionEndTest : ViewModelTest() {
    private class Page(
        val viewModel: AccountViewModel,
        val outbox: FakeOutbox,
        val session: SessionManager,
        /** The requests and the outbox's calls, in the order they happened. */
        val calls: MutableList<String>,
    ) {
        val state get() = viewModel.state.value
    }

    /** The store of the page the last [page] opened, which holds the record of a sign-out until its revoke lands. */
    private var store = MemoryTokenStore()

    private fun tokens(userId: String) = TokenResponse("a-$userId", 900, "r-$userId", "s-$userId", userId)

    /**
     * The page over a session that is [signedInAs] when it opens, or still unknown when null and not [signedOut]. With
     * [showingTheAccount] it opens on a loaded account with an email, a passkey, a device, a passkey this device holds
     * and the authenticator step open on a setup key, so there is something of the account to leave behind.
     */
    private suspend fun TestScope.page(
        signedInAs: String? = "u",
        signedOut: Boolean = false,
        pending: Int = 0,
        logoutGate: CompletableDeferred<Unit>? = null,
        showingTheAccount: Boolean = false,
    ): Page {
        val calls = mutableListOf<String>()
        lateinit var session: SessionManager
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                val route = "${request.method.value} ${request.url.encodedPath}"
                calls += route
                logoutGate?.await()
                respondJson("", HttpStatusCode.NoContent)
            }
        val remote = AuthRemote(client)
        store = MemoryTokenStore()
        session =
            SessionManager(
                remote,
                store,
                clock = FixedClock(Instant.fromEpochSeconds(NOW)),
                revokeScope = CoroutineScope(SupervisorJob() + dispatcher),
            )
        if (signedInAs != null) session.signedIn(tokens(signedInAs))
        if (signedOut) session.signedOut()
        calls.clear()
        val outbox = FakeOutbox(calls).also { it.pendingCount.value = pending }
        val cache = AccountCache()
        val repository =
            AuthRepository(
                remote,
                session,
                DeviceName { null },
                cache,
                analytics = noAnalytics,
            )
        if (showingTheAccount) {
            cache.put(
                AccountSnapshot(
                    account(identities = listOf(identity(IdentityProvider.Email, EMAIL, "i-1"))),
                    listOf(DeviceSession("s1", DEVICE, null, "password", Now, current = true)),
                    listOf(passkey("p1").copy(name = PASSKEY)),
                    Now,
                ),
            )
            repository.rememberDevicePasskeys(listOf("p1"))
        }
        val viewModel = AccountViewModel(repository, outbox)
        if (showingTheAccount) viewModel.showPanel(AccountPanel.AuthenticatorSetup(SETUP_KEY, SETUP_LINK))
        runCurrent()
        return Page(viewModel, outbox, session, calls)
    }

    /** What the page holds of the account once its session is gone: nothing, however the state is printed. */
    private fun assertHoldsNothingOfTheAccount(
        state: AccountUiState,
        message: String,
    ) {
        assertTrue(state.signedOut, message)
        assertEquals(AccountLoad.Failed(AuthProblem.SessionEnded), state.load, message)
        assertNull(state.panel, "$message: no step is open")
        assertEquals(emptyList(), state.devicePasskeyIds, "$message: no passkey of this device is remembered")
        // Every field, present or added later, is in the printed state.
        val printed = state.toString()
        for (secret in listOf(EMAIL, DEVICE, PASSKEY, SETUP_KEY, SETUP_LINK, "i-1", "p1")) {
            assertFalse(secret in printed, "$message: the state still holds $secret")
        }
    }

    @Test
    fun readingTheSessionIsNotTheEndOfIt() =
        runTest(dispatcher) {
            val page = page(signedInAs = null)
            assertFalse(page.state.signedOut, "still unknown")

            page.session.signedIn(tokens("u"))
            advanceUntilIdle()
            assertFalse(page.state.signedOut, "the stored session was read")

            page.session.rememberLabel("u", "Ann")
            page.session.signedIn(tokens("u"))
            advanceUntilIdle()
            assertFalse(page.state.signedOut, "the same account, with its name now known and its tokens renewed")
        }

    @Test
    fun signingOutEndsIt() =
        runTest(dispatcher) {
            val page = page()

            page.session.signedOut()
            advanceUntilIdle()

            assertTrue(page.state.signedOut)
        }

    @Test
    fun anotherAccountSigningInEndsIt() =
        runTest(dispatcher) {
            val page = page()

            page.session.signedIn(tokens("v"))
            advanceUntilIdle()

            assertTrue(page.state.signedOut)
        }

    @Test
    fun anAccountThatSignedInAfterTheReadIsTheOnesThePageIsFor() =
        runTest(dispatcher) {
            val page = page(signedInAs = null)
            page.session.signedIn(tokens("u"))
            advanceUntilIdle()

            page.session.signedIn(tokens("v"))
            advanceUntilIdle()

            assertTrue(page.state.signedOut, "the first account read is the owner, and the next one is not")
        }

    @Test
    fun onceEndedItStaysEndedWhenTheSameAccountSignsInAgain() =
        runTest(dispatcher) {
            val page = page()
            page.session.signedOut()
            advanceUntilIdle()

            page.session.signedIn(tokens("u"))
            advanceUntilIdle()

            assertTrue(page.state.signedOut, "one account's page never shows again, not even to the same account")
        }

    @Test
    fun aPageOpenedWhileSignedOutIsEndedAtOnce() =
        runTest(dispatcher) {
            val page = page(signedInAs = null, signedOut = true)

            assertTrue(page.state.signedOut)
        }

    @Test
    fun aPageOpenedWhileSignedOutIsEndedWhenTheMainDispatcherRunsEverythingAtOnce() =
        runTest(dispatcher) {
            // Main.immediate runs the first collection inside the constructor. Every field must be set by then, which
            // the other tests, on a dispatcher that only queues the launch, can never see.
            Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))

            val page = page(signedInAs = null, signedOut = true)

            assertTrue(page.state.signedOut)
        }

    @Test
    fun signingOutLeavesNothingOfTheAccountInTheState() =
        runTest(dispatcher) {
            val page = page(showingTheAccount = true)
            assertTrue(EMAIL in page.state.toString(), "the page opened on the account")
            assertFalse(page.state.signedOut)

            page.session.signedOut()
            advanceUntilIdle()

            assertHoldsNothingOfTheAccount(page.state, "after signing out")
        }

    @Test
    fun anotherAccountSigningInLeavesNothingOfTheFirstAccountInTheState() =
        runTest(dispatcher) {
            val page = page(showingTheAccount = true)

            page.session.signedIn(tokens("v"))
            advanceUntilIdle()

            assertHoldsNothingOfTheAccount(page.state, "after another account signed in")
        }

    @Test
    fun anEndWhileTheSignOutWaitsLeavesNothingOfTheAccountInTheState() =
        runTest(dispatcher) {
            val page = page(showingTheAccount = true, pending = 2)
            page.viewModel.signOut()
            advanceUntilIdle()
            assertTrue(page.state.busy, "the sign-out waits for the flush")

            page.session.signedOut()
            advanceUntilIdle()

            assertHoldsNothingOfTheAccount(page.state, "after the end while the gate waited")
        }

    @Test
    fun aSignOutThatTheServerAnswersLeavesNothingOfTheAccountInTheState() =
        runTest(dispatcher) {
            val page = page(showingTheAccount = true)

            page.viewModel.signOut()
            advanceUntilIdle()
            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()

            assertHoldsNothingOfTheAccount(page.state, "after the person signed out")
        }

    @Test
    fun anEndWhileTheSignOutWaitsOnItsFlushClosesItAndLeaves() =
        runTest(dispatcher) {
            val page = page(pending = 0)
            page.viewModel.signOut()
            advanceUntilIdle()
            assertTrue(page.state.busy, "the sign-out waits for the flush, and no dialog shows yet")
            assertNull(page.state.signOutGate)

            page.session.signedOut()
            advanceUntilIdle()

            assertNull(page.state.signOutGate)
            assertFalse(page.state.busy, "nothing is left waiting")
            assertTrue(page.state.signedOut)
            assertFalse("POST /v1/auth/logout" in page.calls, "there is no session to sign out of")

            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()
            assertFalse("POST /v1/auth/logout" in page.calls, "the flush that was in the air is for nobody")
        }

    @Test
    fun anEndWhileTheDialogShowsClosesItAndLeaves() =
        runTest(dispatcher) {
            val page = page(pending = 2)
            page.viewModel.signOut()
            advanceUntilIdle()
            page.outbox.answer(FlushResult.NotSaved(2, LibraryFailure.Network))
            advanceUntilIdle()
            assertEquals(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false), page.state.signOutGate)

            page.session.signedIn(tokens("v"))
            advanceUntilIdle()

            assertNull(page.state.signOutGate)
            assertFalse(page.state.busy)
            assertTrue(page.state.signedOut)
        }

    @Test
    fun aSignOutThatForgetsStopsForgettingAndItsRevokeSurvivesThePageThatAskedForIt() =
        runTest(dispatcher) {
            val logoutGate = CompletableDeferred<Unit>()
            val page = page(pending = 2, logoutGate = logoutGate)
            page.viewModel.signOut()
            advanceUntilIdle()
            page.outbox.answer(FlushResult.NotSaved(2, LibraryFailure.Network))
            advanceUntilIdle()
            page.viewModel.retrySignOutSave()
            advanceUntilIdle()
            page.outbox.answer(FlushResult.NotSaved(2, LibraryFailure.Network))
            advanceUntilIdle()

            page.viewModel.signOutAnyway()
            // Only the current moment: the request's own timeout would answer it if the clock were run on.
            runCurrent()
            assertNotNull(store.session?.revokeSince, "the record of the unconfirmed sign-out is kept")
            assertEquals(
                listOf("flush", "flush", "forget", "keep", "POST /v1/auth/logout"),
                page.calls,
                "the sign-out is over and the outbox counts again, while the revoke is in flight",
            )

            // The phone's page closes with the session and takes the view model's scope with it.
            page.viewModel.viewModelScope.cancel()
            logoutGate.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, page.calls.count { it == "POST /v1/auth/logout" }, "the revoke was not cancelled")
            assertNull(
                store.session,
                "its answer was processed after the page's scope was gone, and the record cleared",
            )
            assertEquals(1, page.calls.count { it == "forget" })
        }

    private companion object {
        const val NOW = 1_800_000_000L
        const val EMAIL = "ann@example.test"
        const val DEVICE = "Ann's Pixel"
        const val PASSKEY = "Work laptop"
        const val SETUP_KEY = "JBSWY3DPEHPK3PXP"
        const val SETUP_LINK = "otpauth://totp/Braindance:ann%40example.test?secret=JBSWY3DPEHPK3PXP"
    }
}
