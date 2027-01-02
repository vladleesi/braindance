// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AccountCache
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.FixedClock
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.library.FakeOutbox
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Signing out with library changes on the device: the gate, with a fake outbox and the real session and requests. */
@OptIn(ExperimentalCoroutinesApi::class)
class SignOutGateTest : ViewModelTest() {
    /** The account page over a real session, a backend answering the sign-out routes, and a fake outbox. */
    private class Page(
        val viewModel: AccountViewModel,
        val outbox: FakeOutbox,
        val session: SessionManager,
        /** The requests and the outbox's calls, in the order they happened. */
        val calls: MutableList<String>,
        val trail: MutableList<AccountUiState>,
    ) {
        val state get() = viewModel.state.value
        val gates get() = trail.map { it.signOutGate }

        fun requests(route: String) = calls.count { it == route }
    }

    private suspend fun TestScope.page(
        pending: Int = 0,
        logoutStatus: HttpStatusCode = HttpStatusCode.NoContent,
        deleteStatus: HttpStatusCode = HttpStatusCode.Accepted,
        /** While set, the logout request waits for it, so a test can act while the call is in flight. */
        logoutGate: CompletableDeferred<Unit>? = null,
    ): Page {
        val calls = mutableListOf<String>()
        lateinit var session: SessionManager
        var steppedUp = false
        val client =
            mockBackendClient(dispatcher, auth = { tokens = { session } }) { request ->
                val route = "${request.method.value} ${request.url.encodedPath}"
                calls += route
                when {
                    route == LOGOUT || route == LOGOUT_ALL -> {
                        logoutGate?.await()
                        if (logoutStatus == HttpStatusCode.NoContent) {
                            respondJson("", logoutStatus)
                        } else {
                            respondJson(ERROR, logoutStatus)
                        }
                    }
                    request.method == HttpMethod.Delete && request.url.encodedPath == "/v1/me" ->
                        when {
                            deleteStatus == HttpStatusCode.Unauthorized && !steppedUp ->
                                respondJson(ERROR_STEP_UP, HttpStatusCode.Unauthorized)
                            deleteStatus.value >= SERVER_ERROR -> respondJson(ERROR, deleteStatus)
                            else -> respondJson("""{"erase_after":"2027-01-12T00:00:00Z"}""", HttpStatusCode.Accepted)
                        }
                    route == "POST /v1/me/mfa/verify" -> {
                        steppedUp = true
                        respondJson("", HttpStatusCode.NoContent)
                    }
                    else -> respondJson(ERROR, HttpStatusCode.NotFound)
                }
            }
        val remote = AuthRemote(client)
        val cache = AccountCache()
        session =
            SessionManager(
                remote,
                MemoryTokenStore(),
                clock = FixedClock(Instant.fromEpochSeconds(NOW)),
                onEnded = { calls += "ended" },
                revokeScope = CoroutineScope(SupervisorJob() + dispatcher),
            )
        session.signedIn(TokenResponse("a", 900, "r", "s", "u"))
        calls.clear()
        val outbox = FakeOutbox(calls).also { it.pendingCount.value = pending }
        val viewModel =
            AccountViewModel(
                AuthRepository(
                    remote,
                    session,
                    DeviceName { null },
                    cache,
                    analytics = noAnalytics,
                ),
                outbox,
            )
        val trail = mutableListOf<AccountUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect { trail += it } }
        return Page(viewModel, outbox, session, calls, trail)
    }

    private fun Page.tapSignOut(everywhere: Boolean = false) {
        if (everywhere) viewModel.signOutEverywhere() else viewModel.signOut()
    }

    /** Shows the dialog a tap leads to with [changes] pending: one flush asked, answered not saved for [failure]. */
    private suspend fun TestScope.notSaved(
        changes: Int = 2,
        failure: LibraryFailure = LibraryFailure.Network,
        everywhere: Boolean = false,
    ): Page {
        val page = page(pending = changes)
        page.tapSignOut(everywhere)
        advanceUntilIdle()
        page.outbox.answer(FlushResult.NotSaved(changes, failure))
        advanceUntilIdle()
        return page
    }

    // C2-1: nothing pending

    @Test
    fun nothingPendingSignsOutWithNoDialog() =
        runTest(dispatcher) {
            val page = page(pending = 0)

            page.tapSignOut()
            advanceUntilIdle()
            assertTrue(page.state.busy, "it waits for the flush that settles the device's copy")
            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()

            assertEquals(setOf(null), page.gates.toSet(), "no dialog at any moment")
            assertEquals(1, page.requests(LOGOUT))
            assertTrue(page.state.signedOut)
            assertFalse(page.state.busy)
            assertEquals(listOf("flush", "ended", LOGOUT), page.calls, "no forget: nothing was dropped")
        }

    @Test
    fun nothingPendingOnAllDevicesSignsOutWithNoDialogToo() =
        runTest(dispatcher) {
            val page = page(pending = 0)

            page.tapSignOut(everywhere = true)
            advanceUntilIdle()
            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()

            assertEquals(setOf(null), page.gates.toSet())
            assertEquals(1, page.requests(LOGOUT_ALL))
            assertTrue(page.state.signedOut)
        }

    // C2-2: pending, then saved

    @Test
    fun savingThenSavedSignsOut() =
        runTest(dispatcher) {
            val page = page(pending = 3)

            page.tapSignOut()
            advanceUntilIdle()
            assertEquals(SignOutGate.Saving(3, everywhere = false), page.state.signOutGate)
            assertTrue(page.state.busy)
            assertEquals(0, page.requests(LOGOUT), "nothing is signed out while the changes are being sent")
            assertEquals(listOf(10.seconds), page.outbox.timeouts)
            page.outbox.pendingCount.value = 0
            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()

            assertNull(page.state.signOutGate)
            assertEquals(listOf("flush", "ended", LOGOUT), page.calls)
            assertTrue(page.state.signedOut)
            assertFalse(page.state.busy)
        }

    @Test
    fun theSavingCountFollowsWhatIsPendingAndNeverShowsZero() =
        runTest(dispatcher) {
            val page = page(pending = 3)
            page.tapSignOut()
            advanceUntilIdle()

            page.outbox.pendingCount.value = 2
            advanceUntilIdle()
            assertEquals(SignOutGate.Saving(2, everywhere = false), page.state.signOutGate)
            page.outbox.pendingCount.value = 0
            advanceUntilIdle()
            assertEquals(SignOutGate.Saving(2, everywhere = false), page.state.signOutGate, "the last count above zero")

            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()
            val counts = page.trail.mapNotNull { (it.signOutGate as? SignOutGate.Saving)?.changes }
            assertTrue(counts.isNotEmpty() && counts.all { it > 0 }, "$counts")
        }

    @Test
    fun theDialogDoesNotShowWhileNothingIsPendingEvenWithTheFlushStillRunning() =
        runTest(dispatcher) {
            val page = page(pending = 0)

            page.tapSignOut()
            advanceUntilIdle()
            assertNull(page.state.signOutGate)
            page.outbox.pendingCount.value = 1
            advanceUntilIdle()
            assertEquals(SignOutGate.Saving(1, everywhere = false), page.state.signOutGate, "it shows once it counts")
        }

    // C2-4: every failure

    @Test
    fun eachFailureShowsItsReasonAndKeepsTheSession() =
        runTest(dispatcher) {
            listOf(
                LibraryFailure.Network,
                LibraryFailure.Unavailable,
                LibraryFailure.TooManyRequests,
                LibraryFailure.Other,
            ).forEach { failure ->
                val page = notSaved(changes = 2, failure = failure)

                assertEquals(SignOutGate.NotSaved(2, failure, everywhere = false), page.state.signOutGate, "$failure")
                assertTrue(page.state.busy, "the page stays still behind the dialog")
                assertFalse(page.state.signedOut)
                assertEquals(0, page.requests(LOGOUT), "$failure: no logout")
                assertFalse("forget" in page.calls, "$failure: nothing is forgotten")
            }
        }

    @Test
    fun aFlushThatCouldNotCheckTheStoreShowsUncheckedWithTheSameChoices() =
        runTest(dispatcher) {
            val page = page(pending = 0)
            page.tapSignOut()
            advanceUntilIdle()

            page.outbox.answer(FlushResult.Unchecked)
            advanceUntilIdle()

            assertEquals(SignOutGate.Unchecked(everywhere = false), page.state.signOutGate)
            assertEquals(0, page.requests(LOGOUT))

            page.viewModel.retrySignOutSave()
            advanceUntilIdle()
            assertEquals(SignOutGate.Unchecked(everywhere = false, retrying = true), page.state.signOutGate)
            page.outbox.answer(FlushResult.Unchecked)
            advanceUntilIdle()
            assertEquals(SignOutGate.Unchecked(everywhere = false, retrying = false), page.state.signOutGate)

            page.viewModel.signOutAnyway()
            advanceUntilIdle()
            assertEquals(listOf("flush", "flush", "forget", "ended", "keep", LOGOUT), page.calls)
            assertTrue(page.state.signedOut)
        }

    // C2-5: try again

    @Test
    fun tryAgainSavesAndSignsOut() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2)

            page.viewModel.retrySignOutSave()
            advanceUntilIdle()
            assertEquals(
                SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false, retrying = true),
                page.state.signOutGate,
                "the same dialog, now trying",
            )
            assertEquals(2, page.outbox.flushes.size, "a new flush from this tap")
            assertEquals(listOf(10.seconds, 10.seconds), page.outbox.timeouts)
            page.outbox.pendingCount.value = 0
            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()

            assertNull(page.state.signOutGate)
            assertEquals(1, page.requests(LOGOUT))
            assertTrue(page.state.signedOut)
        }

    @Test
    fun tryAgainFailsAgainInPlace() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2, failure = LibraryFailure.Network)

            page.viewModel.retrySignOutSave()
            advanceUntilIdle()
            page.outbox.answer(FlushResult.NotSaved(2, LibraryFailure.Unavailable))
            advanceUntilIdle()

            assertEquals(
                SignOutGate.NotSaved(2, LibraryFailure.Unavailable, everywhere = false, retrying = false),
                page.state.signOutGate,
                "replaced in place, with its new reason",
            )
            assertEquals(0, page.requests(LOGOUT))
            assertTrue(page.state.busy)
        }

    @Test
    fun tryAgainRunsAFlushBeforeAnyAction() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2)

            page.viewModel.retrySignOutSave()
            advanceUntilIdle()

            assertEquals(0, page.requests(LOGOUT), "a retry asks the outbox again and does not sign out by itself")
            assertEquals(2, page.outbox.flushes.size)
        }

    // C2-6: sign out anyway

    @Test
    fun forgetWrapsOnlyTheCall() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2)

            page.viewModel.signOutAnyway()
            advanceUntilIdle()

            assertEquals(listOf("flush", "forget", "ended", "keep", LOGOUT), page.calls)
            assertNull(page.state.signOutGate)
            assertTrue(page.state.signedOut)
            assertFalse(page.state.busy)
        }

    @Test
    fun anAnywayThatFailsKeepsCountingAndStaysSignedIn() =
        runTest(dispatcher) {
            val page = page(pending = 2, logoutStatus = HttpStatusCode.TooManyRequests)
            page.tapSignOut(everywhere = true)
            advanceUntilIdle()
            page.outbox.answer(FlushResult.NotSaved(2, LibraryFailure.Network))
            advanceUntilIdle()

            page.viewModel.signOutAnyway()
            advanceUntilIdle()

            assertEquals(listOf("flush", "forget", LOGOUT_ALL, "keep"), page.calls)
            assertNotNull(page.state.problem, "the problem shows")
            assertFalse(page.state.signedOut, "the account stays signed in")
            assertFalse(page.state.busy)
            assertNull(page.state.signOutGate)
        }

    // C2-7: cancel, a late answer, a second tap

    @Test
    fun cancelKeepsTheSessionAndChanges() =
        runTest(dispatcher) {
            listOf("saving", "not saved", "unchecked").forEach { where ->
                val page = page(pending = 2)
                page.tapSignOut()
                advanceUntilIdle()
                when (where) {
                    "not saved" -> page.outbox.answer(FlushResult.NotSaved(2, LibraryFailure.Network))
                    "unchecked" -> page.outbox.answer(FlushResult.Unchecked)
                    else -> Unit
                }
                advanceUntilIdle()

                page.viewModel.cancelSignOut()
                advanceUntilIdle()

                assertNull(page.state.signOutGate, where)
                assertFalse(page.state.busy, where)
                assertFalse(page.state.signedOut, where)
                assertEquals(0, page.requests(LOGOUT), "$where: no logout")
                assertFalse("forget" in page.calls, where)
                assertEquals(AuthState.SignedIn("u"), page.session.state.value, where)
            }
        }

    @Test
    fun aLateSavedAfterCancelDoesNothing() =
        runTest(dispatcher) {
            val page = page(pending = 2)
            page.tapSignOut()
            advanceUntilIdle()

            page.viewModel.cancelSignOut()
            page.outbox.pendingCount.value = 0
            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()

            assertEquals(0, page.requests(LOGOUT), "the late answer signs nothing out")
            assertFalse(page.state.signedOut)
            assertFalse(page.state.busy)
            assertNull(page.state.signOutGate)
        }

    @Test
    fun aSecondTapStartsNoSecondFlush() =
        runTest(dispatcher) {
            val page = page(pending = 2)

            page.viewModel.signOut()
            page.viewModel.signOut()
            page.viewModel.signOutEverywhere()
            advanceUntilIdle()

            assertEquals(1, page.outbox.flushes.size)
        }

    @Test
    fun aTapWhileTheFirstFlushIsInFlightAfterACancelDoesNotDriveTheSecondGate() =
        runTest(dispatcher) {
            val page = page(pending = 2)
            page.tapSignOut()
            advanceUntilIdle()
            page.viewModel.cancelSignOut()
            advanceUntilIdle()

            page.tapSignOut()
            advanceUntilIdle()
            assertEquals(2, page.outbox.flushes.size)
            page.outbox.answer(FlushResult.Saved, flush = 0)
            advanceUntilIdle()
            assertEquals(0, page.requests(LOGOUT), "the first flush's answer is for nobody")
            assertEquals(SignOutGate.Saving(2, everywhere = false), page.state.signOutGate)

            page.outbox.pendingCount.value = 0
            page.outbox.answer(FlushResult.Saved, flush = 1)
            advanceUntilIdle()
            assertEquals(1, page.requests(LOGOUT), "one logout, after the second answer")
        }

    @Test
    fun retryAndAnywayWhileRetryingAreIgnoredByTheViewModelItself() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2)
            page.viewModel.retrySignOutSave()
            advanceUntilIdle()

            page.viewModel.retrySignOutSave()
            page.viewModel.retrySignOutSave()
            page.viewModel.signOutAnyway()
            advanceUntilIdle()

            assertEquals(2, page.outbox.flushes.size, "one flush for the sequence, besides the first")
            assertEquals(0, page.requests(LOGOUT))
            assertFalse("forget" in page.calls)
            assertIs<SignOutGate.NotSaved>(page.state.signOutGate)
        }

    @Test
    fun cancelAfterTheActionStartedIsANoOp() =
        runTest(dispatcher) {
            val inFlight = CompletableDeferred<Unit>()
            val page = page(pending = 2, logoutGate = inFlight)
            page.tapSignOut()
            advanceUntilIdle()
            page.outbox.pendingCount.value = 0
            page.outbox.answer(FlushResult.Saved)
            // The answer is delivered and the sign-out is over here, while its revoke is sent and not answered yet.
            testScheduler.runCurrent()
            assertEquals(1, page.requests(LOGOUT))

            page.viewModel.cancelSignOut()
            testScheduler.runCurrent()

            assertTrue(page.state.signedOut, "the page is signed out at once, without waiting for the revoke")
            assertFalse(page.state.busy)
            assertNull(page.state.signOutGate)
            inFlight.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, page.requests(LOGOUT), "the logout was not cancelled")
            assertTrue(page.state.signedOut)
            assertFalse(page.state.busy)
        }

    @Test
    fun theDevicePageLeavesBeforeTheBackendAnswersTheRevoke() =
        runTest(dispatcher) {
            val inFlight = CompletableDeferred<Unit>()
            val page = page(pending = 0, logoutGate = inFlight)
            page.tapSignOut()
            advanceUntilIdle()
            page.outbox.answer(FlushResult.Saved)
            testScheduler.runCurrent()

            assertTrue(page.state.signedOut, "signed out with the revoke still unanswered")
            assertFalse(page.state.busy)
            assertFalse(page.state.signingOutEverywhere)
            assertEquals(1, page.requests(LOGOUT))
        }

    @Test
    fun signOutOnAllDevicesWaitsForTheBackendAndShowsProgressWhileItDoes() =
        runTest(dispatcher) {
            val inFlight = CompletableDeferred<Unit>()
            val page = page(pending = 0, logoutGate = inFlight)
            page.tapSignOut(everywhere = true)
            advanceUntilIdle()
            page.outbox.answer(FlushResult.Saved)
            testScheduler.runCurrent()

            assertTrue(page.state.busy)
            assertTrue(page.state.signingOutEverywhere, "its button shows progress")
            assertFalse(page.state.signedOut, "the backend must confirm before the page leaves")

            inFlight.complete(Unit)
            advanceUntilIdle()
            assertTrue(page.state.signedOut)
            assertFalse(page.state.busy)
            assertFalse(page.state.signingOutEverywhere)
        }

    @Test
    fun aChangeDuringTheLogoutOpensNoDialog() =
        runTest(dispatcher) {
            val inFlight = CompletableDeferred<Unit>()
            val page = page(pending = 2, logoutGate = inFlight)
            page.tapSignOut()
            advanceUntilIdle()
            page.outbox.pendingCount.value = 0
            page.outbox.answer(FlushResult.Saved)
            testScheduler.runCurrent()
            assertEquals(1, page.requests(LOGOUT))

            page.outbox.pendingCount.value = 1
            advanceUntilIdle()

            assertNull(page.state.signOutGate, "what is made while signing out is counted by the wipe, not asked about")
            assertEquals(setOf(SignOutGate.Saving(2, everywhere = false), null), page.gates.toSet())
            inFlight.complete(Unit)
            advanceUntilIdle()
            assertTrue(page.state.signedOut)
        }

    @Test
    fun aNotSavedWithNothingInItSignsOutLikeSaved() =
        runTest(dispatcher) {
            val page = page(pending = 1)
            page.tapSignOut()
            advanceUntilIdle()

            page.outbox.answer(FlushResult.NotSaved(0, LibraryFailure.Network))
            advanceUntilIdle()

            assertEquals(1, page.requests(LOGOUT), "a dialog that claimed nothing is waiting would be nonsense")
            assertTrue(page.state.signedOut)
            assertTrue(page.gates.none { it is SignOutGate.NotSaved })
        }

    @Test
    fun aRefusedChangeIsSaidBeforeSigningOut() =
        runTest(dispatcher) {
            val page = page(pending = 1)
            page.tapSignOut()
            advanceUntilIdle()
            page.outbox.answer(FlushResult.Refused)
            advanceUntilIdle()
            // The count may reach zero only after the answer, and there is nothing for another try to send.
            page.outbox.pendingCount.value = 0
            advanceUntilIdle()
            assertEquals(SignOutGate.NotSaved(0, LibraryFailure.Other, everywhere = false), page.state.signOutGate)
            assertEquals(1, page.outbox.flushes.size)
            assertEquals(0, page.requests(LOGOUT))

            page.viewModel.signOutAnyway()
            advanceUntilIdle()
            assertEquals(1, page.requests(LOGOUT))
        }

    @Test
    fun anywayAndCancelAfterTheGateClosedDoNothing() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2)
            page.viewModel.cancelSignOut()
            advanceUntilIdle()
            val calls = page.calls.toList()

            page.viewModel.signOutAnyway()
            page.viewModel.retrySignOutSave()
            page.viewModel.cancelSignOut()
            advanceUntilIdle()

            assertEquals(calls, page.calls, "no call, no request")
        }

    // C2-8: the session ends while the gate is open

    @Test
    fun aSessionEndedAnswerClosesTheGateAndLeavesWithNoLogout() =
        runTest(dispatcher) {
            val page = page(pending = 2)
            page.tapSignOut()
            advanceUntilIdle()

            page.outbox.answer(FlushResult.SessionEnded)
            advanceUntilIdle()

            assertNull(page.state.signOutGate)
            assertTrue(page.state.signedOut)
            assertFalse(page.state.busy)
            assertEquals(0, page.requests(LOGOUT))
        }

    @Test
    fun aSessionEndWhileNotSavedShowsClosesTheGate() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2)

            page.session.signedOut()
            advanceUntilIdle()

            assertNull(page.state.signOutGate)
            assertTrue(page.state.signedOut)
            assertFalse(page.state.busy)
            assertEquals(0, page.requests(LOGOUT))
            assertFalse("forget" in page.calls)
        }

    @Test
    fun aSessionEndWhileRetryingClosesTheGateToo() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2)
            page.viewModel.retrySignOutSave()
            advanceUntilIdle()

            page.session.signedOut()
            advanceUntilIdle()
            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()

            assertNull(page.state.signOutGate)
            assertTrue(page.state.signedOut)
            assertEquals(0, page.requests(LOGOUT), "the retry's late answer runs nothing")
        }

    // C2-11: the session is gone when the tap's flush answers

    @Test
    fun aSessionAlreadyGoneLeavesAtOnce() =
        runTest(dispatcher) {
            val page = page(pending = 0)
            page.session.signedOut()
            advanceUntilIdle()
            page.calls.clear()

            page.tapSignOut()
            advanceUntilIdle()
            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()

            assertEquals(0, page.requests(LOGOUT), "no logout with no token")
            assertEquals(0, page.requests(LOGOUT_ALL))
            assertTrue(page.state.signedOut)
            assertFalse(page.state.busy)
            assertNull(page.state.signOutGate)
        }

    // C2-13: changes saved meanwhile

    @Test
    fun changesSavedMeanwhileContinueTheSignOut() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2)

            page.outbox.pendingCount.value = 1
            advanceUntilIdle()
            assertEquals(SignOutGate.NotSaved(1, LibraryFailure.Network, everywhere = false), page.state.signOutGate)
            page.outbox.pendingCount.value = 0
            advanceUntilIdle()
            assertEquals(3, page.outbox.flushes.size, "it asks the outbox again each time fewer wait")
            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()

            assertEquals(1, page.requests(LOGOUT))
            assertFalse("forget" in page.calls, "nothing was dropped, so nothing is forgotten")
            assertTrue(page.state.signedOut)
        }

    @Test
    fun changesSavedMeanwhileWhileTheSessionEndedNeverRunTheAction() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2)

            page.outbox.pendingCount.value = 0
            page.session.signedOut()
            advanceUntilIdle()
            page.outbox.answer(FlushResult.SessionEnded)
            advanceUntilIdle()

            assertEquals(0, page.requests(LOGOUT))
            assertTrue(page.state.signedOut)
        }

    @Test
    fun changesSavedWhileRetryingDoNotContinueOnTheirOwn() =
        runTest(dispatcher) {
            val page = notSaved(changes = 2)
            page.viewModel.retrySignOutSave()
            advanceUntilIdle()

            page.outbox.pendingCount.value = 0
            advanceUntilIdle()

            assertEquals(2, page.outbox.flushes.size, "no flush of its own while one runs for the tap")
            page.outbox.answer(FlushResult.Saved)
            advanceUntilIdle()
            assertEquals(1, page.requests(LOGOUT), "a single logout")
        }

    // C2-10: deleting the account

    @Test
    fun deletionForgetsWithoutAGate() =
        runTest(dispatcher) {
            val page = page(pending = 3)

            page.viewModel.deleteAccount()
            advanceUntilIdle()

            assertEquals(listOf("forget", DELETE, "ended", "keep"), page.calls)
            assertEquals(0, page.outbox.flushes.size, "nothing is sent for an account that is erased")
            assertEquals(setOf(null), page.gates.toSet())
            assertTrue(page.state.signedOut)
        }

    @Test
    fun aStepUpBeforeDeletionStillForgets() =
        runTest(dispatcher) {
            val page = page(pending = 3, deleteStatus = HttpStatusCode.Unauthorized)

            page.viewModel.deleteAccount()
            advanceUntilIdle()
            assertEquals(AccountPanel.StepUp(withAuthenticator = true), page.state.panel)
            assertEquals(listOf("forget", DELETE, "keep"), page.calls, "the first attempt forgot and restored")
            page.calls.clear()

            page.viewModel.stepUpWithCode("123456")
            advanceUntilIdle()

            assertEquals(
                listOf("POST /v1/me/mfa/verify", "forget", DELETE, "ended", "keep"),
                page.calls,
                "the retry carries the forget choice",
            )
            assertTrue(page.state.signedOut)
        }

    @Test
    fun aFailedDeletionKeepsCounting() =
        runTest(dispatcher) {
            val page = page(pending = 3, deleteStatus = HttpStatusCode.ServiceUnavailable)

            page.viewModel.deleteAccount()
            advanceUntilIdle()

            assertEquals(listOf("forget", DELETE, "keep"), page.calls)
            assertNotNull(page.state.problem)
            assertFalse(page.state.signedOut)
        }

    private companion object {
        const val NOW = 1_800_000_000L
        const val LOGOUT = "POST /v1/auth/logout"
        const val LOGOUT_ALL = "POST /v1/auth/logout-all"
        const val DELETE = "DELETE /v1/me"
        const val SERVER_ERROR = 500
        const val ERROR = """{"error":{"code":"unavailable","message":"m","request_id":"x"}}"""
        const val ERROR_STEP_UP = """{"error":{"code":"second_factor_required","message":"m","request_id":"x"}}"""
    }
}
