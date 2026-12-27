// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.lifecycle.viewModelScope
import androidx.sqlite.SQLiteException
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.ui.account.AccountPanel
import dev.vladleesi.braindanceapp.ui.account.AccountViewModel
import dev.vladleesi.braindanceapp.ui.account.SignOutGate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * Signing out with changes made on the device, through the real session manager, the real repository over a real
 * database, the real fake of the library API, and the account page's view model (criteria C2-1 to C2-17). Each test
 * names its probe of `c2-probes.md`.
 */
class SignOutJourneyTest {
    private val logout = AuthFake.LOGOUT
    private val sync = AuthFake.SYNC

    private val Harness.stored: Int get() = backend.liveEntries().size

    @Test
    fun nothingPendingDeletesTheStore() =
        journeyTest { harness ->
            harness.signedInAndSynced()
            val viewModel = harness.accountViewModel()
            val trail = trailOf(viewModel)

            viewModel.signOut()
            harness.pass(2.seconds)

            assertEquals(setOf(null), trail.everyGateWas, "no dialog at any moment")
            assertEquals(1, harness.auth.count(logout))
            assertTrue(viewModel.state.value.signedOut)
            assertFalse(harness.files.exists())
            assertEquals(0, harness.repository.lost.value.count)
        }

    @Test
    fun nothingPendingOnAllDevicesDeletesTheStoreToo() =
        journeyTest { harness ->
            harness.signedInAndSynced()
            val viewModel = harness.accountViewModel()
            val trail = trailOf(viewModel)

            viewModel.signOutEverywhere()
            harness.pass(2.seconds)

            assertEquals(setOf(null), trail.everyGateWas)
            assertEquals(1, harness.auth.count(AuthFake.LOGOUT_ALL))
            assertTrue(viewModel.state.value.signedOut)
            assertFalse(harness.files.exists())
            assertEquals(0, harness.repository.lost.value.count)
        }

    // P1 (C2-2): every change reaches the server before the logout request

    @Test
    fun changesReachTheServerBeforeTheLogout() =
        journeyTest { harness ->
            harness.signedInWithPending(3)
            harness.goOnline()
            val held = harness.hold("POST sync", 1)
            val viewModel = harness.accountViewModel()
            val trail = trailOf(viewModel)

            viewModel.signOut()
            harness.settle()
            assertEquals(SignOutGate.Saving(3, everywhere = false), viewModel.state.value.signOutGate)
            assertTrue(viewModel.state.value.busy)
            harness.pass(2.seconds)
            held.complete(Unit)
            harness.pass(3.seconds)

            assertEquals(listOf(null, SignOutGate.Saving(3, everywhere = false), null), trail.gates)
            val syncs = harness.log.positionsOf(sync)
            val logouts = harness.log.positionsOf(logout)
            assertEquals(1, logouts.size, "one logout")
            assertTrue(syncs.isNotEmpty() && syncs.max() < logouts.single(), "every send came before: ${harness.log}")
            assertEquals(3, harness.stored, "the server holds all three")
            assertEquals(0, harness.repository.lost.value.count)
            assertEquals(0, harness.repository.pending.value)
            assertFalse(harness.files.exists())
            assertTrue(viewModel.state.value.signedOut)
            assertFalse(viewModel.state.value.busy)
        }

    // P2 (C2-3): a sign-out at start-up, before the store has counted what it holds

    @Test
    fun aSignOutAtStartUpSavesStoredChanges() =
        journeyTest { harness ->
            harness.signedInWithPending(2)
            harness.stop()
            harness.goOnline()
            harness.start()
            val viewModel = harness.accountViewModel()
            val trail = trailOf(viewModel)

            viewModel.signOut()
            harness.pass(5.seconds)

            assertEquals(2, harness.stored, "both stored changes were sent")
            assertEquals(0, harness.repository.lost.value.count)
            val syncs = harness.log.positionsOf(sync)
            val logouts = harness.log.positionsOf(logout)
            assertTrue(syncs.isNotEmpty() && logouts.size == 1 && syncs.max() < logouts.single(), "${harness.log}")
            assertFalse(harness.files.exists())
            assertTrue(viewModel.state.value.signedOut)
            assertTrue(trail.gates.contains(SignOutGate.Saving(2, everywhere = false)), "${trail.gates}")
        }

    @Test
    fun aSignOutWhileTheSessionIsStillBeingReadSavesStoredChanges() =
        journeyTest(tokenStore = SlowTokenStore()) { harness ->
            val store = harness.tokenStore as SlowTokenStore
            harness.signedInWithPending(2)
            harness.stop()
            harness.goOnline()
            store.readDelay = 3.seconds
            harness.start()
            val viewModel = harness.accountViewModel()
            val started = harness.clock.now()

            viewModel.signOut()
            harness.pass(6.seconds)

            assertEquals(AuthState.SignedOut, harness.manager.state.value)
            assertEquals(2, harness.stored)
            assertEquals(0, harness.repository.lost.value.count)
            assertTrue(viewModel.state.value.signedOut)
            assertTrue(harness.clock.now() - started <= 10.seconds, "within the time bound")
        }

    @Test
    fun aSignOutWhileTheStoreOpensSlowlySavesStoredChanges() =
        journeyTest(files = FlakyDatabaseFiles()) { harness ->
            val files = harness.files as FlakyDatabaseFiles
            harness.signedInWithPending(2)
            harness.stop()
            harness.goOnline()
            val opening = CompletableDeferred<Unit>()
            files.hold = opening
            harness.start()
            val viewModel = harness.accountViewModel()

            viewModel.signOut()
            harness.pass(3.seconds)
            opening.complete(Unit)
            harness.pass(5.seconds)

            assertEquals(2, harness.stored)
            assertEquals(0, harness.repository.lost.value.count)
            assertTrue(viewModel.state.value.signedOut)
        }

    // P3 (C2-4): a store that is not open in time is not a store with nothing in it

    @Test
    fun aStoreThatOpensTooSlowlyIsNotCheckedAndNothingIsDeleted() =
        journeyTest(files = FlakyDatabaseFiles()) { harness ->
            val files = harness.files as FlakyDatabaseFiles
            harness.signedInWithPending(2)
            harness.stop()
            harness.goOnline()
            val opening = CompletableDeferred<Unit>()
            files.hold = opening
            harness.start()
            val viewModel = harness.accountViewModel()

            viewModel.signOut()
            harness.pass(11.seconds)

            assertEquals(SignOutGate.Unchecked(everywhere = false), viewModel.state.value.signOutGate)
            assertTrue(viewModel.state.value.busy)
            assertFalse(viewModel.state.value.signedOut)
            assertEquals(0, harness.auth.count(logout))
            assertTrue(files.exists())
            opening.complete(Unit)
            harness.pass(5.seconds)
            assertEquals(0, harness.repository.lost.value.count)
            assertEquals(2, harness.stored, "the stored changes were still there, and the background sync sent them")
        }

    // P4 (C2-14): a store that cannot open

    private suspend fun Harness.withAStoreThatCannotOpen(
        files: FlakyDatabaseFiles,
        pending: Int = 1,
    ) {
        signedInWithPending(pending)
        stop()
        goOnline()
        files.failure = SQLiteException("Error code: 13, message: database or disk is full")
        start()
        settle()
    }

    @Test
    fun aStoreThatCannotOpenShowsUncheckedAndTryAgainSavesAndSignsOut() =
        journeyTest(files = FlakyDatabaseFiles()) { harness ->
            val files = harness.files as FlakyDatabaseFiles
            harness.withAStoreThatCannotOpen(files)
            val viewModel = harness.accountViewModel()
            val trail = trailOf(viewModel)

            viewModel.signOut()
            harness.pass(2.seconds)
            assertEquals(SignOutGate.Unchecked(everywhere = false), viewModel.state.value.signOutGate)
            assertEquals(0, harness.auth.count(logout))
            assertTrue(files.exists())

            files.failure = null
            viewModel.retrySignOutSave()
            harness.pass(3.seconds)

            assertEquals(1, harness.stored)
            val syncs = harness.log.positionsOf(sync)
            assertTrue(syncs.isNotEmpty() && syncs.max() < harness.log.positionsOf(logout).single(), "${harness.log}")
            assertEquals(0, harness.repository.lost.value.count)
            assertTrue(viewModel.state.value.signedOut)
            assertTrue(trail.gates.any { it is SignOutGate.Unchecked && it.retrying }, "it said it was trying again")
        }

    @Test
    fun aStoreThatStillCannotOpenShowsUncheckedAgainAfterTryAgain() =
        journeyTest(files = FlakyDatabaseFiles()) { harness ->
            val files = harness.files as FlakyDatabaseFiles
            harness.withAStoreThatCannotOpen(files)
            val viewModel = harness.accountViewModel()
            viewModel.signOut()
            harness.pass(2.seconds)
            val before = files.opens

            viewModel.retrySignOutSave()
            harness.pass(3.seconds)

            assertEquals(SignOutGate.Unchecked(everywhere = false, retrying = false), viewModel.state.value.signOutGate)
            assertEquals(before + 1, files.opens, "it asked the store to open once more")
            assertEquals(0, harness.auth.count(logout))
            assertTrue(files.exists())
        }

    @Test
    fun signingOutAnywayFromUncheckedDeletesTheStoreWithNoMessage() =
        journeyTest(files = FlakyDatabaseFiles()) { harness ->
            val files = harness.files as FlakyDatabaseFiles
            harness.withAStoreThatCannotOpen(files)
            val viewModel = harness.accountViewModel { RecordingOutbox(it, harness.log) }
            viewModel.signOut()
            harness.pass(2.seconds)
            assertIs<SignOutGate.Unchecked>(viewModel.state.value.signOutGate)
            harness.log.clear()

            viewModel.signOutAnyway()
            harness.pass(3.seconds)

            val calls = harness.log.filter { it == "forget" || it == "keep" || it == logout }
            assertEquals(listOf("forget", "keep", logout), calls, "signed out first, then the revoke")
            assertFalse(files.exists())
            assertEquals(0, harness.repository.lost.value.count, "no dialog for what the player chose to drop")
            assertTrue(viewModel.state.value.signedOut)
        }

    @Test
    fun cancelFromUncheckedKeepsTheFilesAndALaterForegroundSendsTheChange() =
        journeyTest(files = FlakyDatabaseFiles()) { harness ->
            val files = harness.files as FlakyDatabaseFiles
            harness.withAStoreThatCannotOpen(files)
            val viewModel = harness.accountViewModel()
            viewModel.signOut()
            harness.pass(2.seconds)

            viewModel.cancelSignOut()
            harness.settle()
            assertNull(viewModel.state.value.signOutGate)
            assertFalse(viewModel.state.value.busy)
            assertTrue(files.exists())
            assertEquals(0, harness.auth.count(logout))

            files.failure = null
            harness.repository.foreground()
            harness.pass(30.seconds)

            assertEquals(1, harness.stored, "a later adoption sent the change")
            assertEquals(AuthState.SignedIn("user-a"), harness.manager.state.value)
        }

    // P5, P6, P7 (C2-8): the session ends while the gate is open

    @Test
    fun aSessionEndDuringTheSaveShowsTheLostCount() =
        journeyTest { harness ->
            harness.signedInWithPending(2)
            harness.goOnline()
            harness.backend.script = { route, _ -> if (route == "POST sync") Scripted.Status(401) else null }
            harness.auth.refuseRefresh = true
            val viewModel = harness.accountViewModel()
            val trail = trailOf(viewModel)

            viewModel.signOut()
            harness.pass(5.seconds)

            assertEquals(listOf(sync, AuthFake.REFRESH), harness.log, "one send, one refresh, no second, no logout")
            assertEquals(2, harness.repository.lost.value.count, "exactly the two, though the session ended twice")
            assertFalse(harness.files.exists())
            assertTrue(trail.everyGateWas.none { it is SignOutGate.NotSaved }, "never a not saved dialog")
            assertNull(viewModel.state.value.signOutGate)
            assertFalse(viewModel.state.value.busy)
            assertTrue(viewModel.state.value.signedOut)
        }

    @Test
    fun aSessionEndedElsewhereWhileASendIsInFlightShowsTheLostCountOnce() =
        journeyTest { harness ->
            harness.signedInWithPending(1)
            harness.goOnline()
            val held = harness.holdAfterApply("POST sync", 1)
            val viewModel = harness.accountViewModel()
            val trail = trailOf(viewModel)

            viewModel.signOut()
            harness.pass(2.seconds)
            harness.auth.refuseRefresh = true
            harness.manager.refreshAfterRejection("a1")
            harness.pass(1.seconds)
            held.complete(Unit)
            harness.pass(3.seconds)

            assertEquals(0, harness.auth.count(logout))
            assertEquals(1, harness.repository.lost.value.count, "the send whose answer never came counts as lost")
            assertEquals(listOf(null, SignOutGate.Saving(1, everywhere = false), null), trail.gates)
            val leaves = trail.states.zipWithNext().count { (before, after) -> !before.signedOut && after.signedOut }
            assertEquals(1, leaves, "one transition to signed out")
            assertTrue(viewModel.state.value.signedOut)
            assertFalse(viewModel.state.value.busy)
        }

    @Test
    fun aSessionEndWhileNotSavedClosesTheGateAndShowsTheLostCount() =
        journeyTest { harness ->
            harness.signedInWithPending(2)
            val viewModel = harness.accountViewModel { RecordingOutbox(it, harness.log) }
            viewModel.signOut()
            harness.pass(NOT_SAVED_AFTER)
            assertEquals(
                SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false),
                viewModel.state.value.signOutGate,
            )
            harness.log.clear()

            harness.auth.refuseRefresh = true
            harness.manager.refreshAfterRejection("a1")
            harness.pass(1.seconds)

            assertNull(viewModel.state.value.signOutGate)
            assertFalse(viewModel.state.value.busy)
            assertTrue(viewModel.state.value.signedOut)
            assertEquals(0, harness.auth.count(logout))
            assertEquals(2, harness.repository.lost.value.count)
            assertFalse(harness.files.exists(), "nothing made the copy again after the wipe")
            assertFalse("forget" in harness.log, "nothing was forgotten")
        }

    // P8, P9 (C2-6): signing out anyway

    @Test
    fun signOutAnywayDropsChangesWithoutAMessage() =
        journeyTest { harness ->
            harness.signedInWithPending(2)
            val viewModel = harness.accountViewModel { RecordingOutbox(it, harness.log) }
            viewModel.signOut()
            harness.pass(NOT_SAVED_AFTER)
            assertIs<SignOutGate.NotSaved>(viewModel.state.value.signOutGate)
            val held = CompletableDeferred<Unit>()
            harness.auth.gate = { route, _ -> if (route == logout) held.await() }
            harness.log.clear()

            viewModel.signOutAnyway()
            harness.pass(1.seconds)
            assertEquals(
                listOf("forget", "keep", logout),
                harness.log.filter { it in setOf("forget", "keep", logout) },
                "signed out and counting again while the revoke is still unanswered",
            )
            held.complete(Unit)
            harness.pass(2.seconds)

            assertEquals(
                listOf("forget", "keep", logout),
                harness.log.filter { it in setOf("forget", "keep", logout) },
            )
            assertFalse(harness.files.exists())
            assertEquals(0, harness.repository.lost.value.count)
            assertTrue(viewModel.state.value.signedOut)
        }

    @Test
    fun aChangeMadeWhileTheRevokeIsStillUnansweredFindsTheDeviceSignedOutAndOpensNoDialog() =
        journeyTest { harness ->
            harness.signedInWithPending(2)
            harness.goOnline()
            val held = CompletableDeferred<Unit>()
            harness.auth.gate = { route, _ -> if (route == logout) held.await() }
            val viewModel = harness.accountViewModel()
            val trail = trailOf(viewModel)

            viewModel.signOut()
            harness.pass(3.seconds)
            // The device is signed out already, with the revoke still on its way: there is no call left to wait for.
            assertTrue(viewModel.state.value.signedOut)
            assertEquals(0, harness.repository.pending.value)
            val gatesBefore = trail.gates
            harness.repository.readGame(9)
            harness.repository.setStatus(9, LibraryStatus.Playing)
            harness.settle()
            assertEquals(gatesBefore, trail.gates, "a change after the sign-out opens no dialog")
            assertNull(viewModel.state.value.signOutGate)
            held.complete(Unit)
            harness.pass(2.seconds)

            assertEquals(0, harness.repository.lost.value.count, "nothing is counted for a signed-out device")
        }

    @Test
    fun aFailedSignOutEverywhereAnywayKeepsCounting() =
        journeyTest { harness ->
            harness.signedInWithPending(3)
            val viewModel = harness.accountViewModel { RecordingOutbox(it, harness.log) }
            viewModel.signOutEverywhere()
            harness.pass(NOT_SAVED_AFTER)
            assertIs<SignOutGate.NotSaved>(viewModel.state.value.signOutGate)
            harness.auth.script = { route, _ -> if (route == AuthFake.LOGOUT_ALL) Scripted.Unreachable else null }
            harness.log.clear()

            viewModel.signOutAnyway()
            harness.pass(30.seconds)

            assertNotNull(viewModel.state.value.problem, "the problem shows")
            assertFalse(viewModel.state.value.signedOut, "still signed in")
            assertEquals("keep", harness.log.last { it == "forget" || it == "keep" }, "counting was restored")
            harness.auth.refuseRefresh = true
            harness.manager.refreshAfterRejection("a1")
            harness.pass(1.seconds)
            assertEquals(3, harness.repository.lost.value.count)
        }

    @Test
    fun leavingTheScreenDuringAnAnywaySignOutStillRestoresCounting() =
        journeyTest { harness ->
            harness.signedInWithPending(3)
            val viewModel = harness.accountViewModel { RecordingOutbox(it, harness.log) }
            viewModel.signOut()
            harness.pass(NOT_SAVED_AFTER)
            val held = CompletableDeferred<Unit>()
            harness.auth.gate = { route, _ -> if (route == logout) held.await() }
            viewModel.signOutAnyway()
            harness.pass(1.seconds)

            viewModel.viewModelScope.cancel()
            harness.pass(1.seconds)

            assertEquals("keep", harness.log.last { it == "forget" || it == "keep" })
        }

    @Test
    fun leavingTheScreenWhileTheSessionIsBeingForgottenKeepsTheSessionAndCountsAgain() =
        journeyTest(tokenStore = SlowTokenStore()) { harness ->
            val store = harness.tokenStore as SlowTokenStore
            harness.signedInWithPending(3)
            val viewModel = harness.accountViewModel { RecordingOutbox(it, harness.log) }
            viewModel.signOut()
            harness.pass(NOT_SAVED_AFTER)
            val clearing = CompletableDeferred<Unit>()
            store.clearGate = clearing
            viewModel.signOutAnyway()
            harness.pass(1.seconds)
            assertEquals(0, harness.auth.count(logout), "the server is told after the device forgot, which it has not")

            viewModel.viewModelScope.cancel()
            harness.pass(1.seconds)

            assertEquals("keep", harness.log.last { it == "forget" || it == "keep" })
            assertEquals(AuthState.SignedIn("user-a"), harness.manager.state.value, "the device still holds it")
            store.clearGate = null
            harness.auth.refuseRefresh = true
            harness.manager.refreshAfterRejection("a1")
            harness.pass(1.seconds)
            assertEquals(3, harness.repository.lost.value.count, "a later refusal counts what was never sent")
        }

    // P13 (C2-1): the count the dialog shows is never zero

    @Test
    fun theSavingCountIsNeverZero() =
        journeyTest { harness ->
            harness.signedInWithPending(1)
            harness.goOnline()
            val viewModel = harness.accountViewModel()
            val trail = trailOf(viewModel)

            viewModel.signOut()
            harness.pass(3.seconds)

            val counts = trail.states.mapNotNull { (it.signOutGate as? SignOutGate.Saving)?.changes }
            assertTrue(counts.isNotEmpty() && counts.all { it > 0 }, "$counts")
            assertTrue(viewModel.state.value.signedOut)
        }

    // P15 (C2-10): deleting the account

    private suspend fun Harness.pendingBeforeDeleting(): AccountViewModel {
        signedInWithPending(3)
        auth.stepUpRequired = true
        val viewModel = accountViewModel { RecordingOutbox(it, log) }
        viewModel.deleteAccount()
        pass(1.seconds)
        return viewModel
    }

    @Test
    fun deletionForgetsWithoutAGateAndAStepUpStillForgets() =
        journeyTest { harness ->
            val viewModel = harness.pendingBeforeDeleting()
            assertEquals(AccountPanel.StepUp(withAuthenticator = true), viewModel.state.value.panel)
            assertNull(viewModel.state.value.signOutGate)
            assertEquals(
                listOf("forget", AuthFake.DELETE_ACCOUNT, "keep"),
                harness.log.filter { it == "forget" || it == "keep" || it == AuthFake.DELETE_ACCOUNT },
            )
            harness.log.clear()

            viewModel.stepUpWithCode("123456")
            harness.pass(3.seconds)

            assertEquals(
                listOf("forget", AuthFake.DELETE_ACCOUNT, "keep"),
                harness.log.filter { it == "forget" || it == "keep" || it == AuthFake.DELETE_ACCOUNT },
                "the retry carries the forget choice",
            )
            assertEquals(0, harness.repository.lost.value.count, "no lost dialog after a deletion")
            assertFalse(harness.files.exists())
            assertTrue(viewModel.state.value.signedOut)
        }

    @Test
    fun aStepUpBeforeDeletionThatIsNotAnsweredKeepsCounting() =
        journeyTest { harness ->
            harness.pendingBeforeDeleting()

            harness.auth.refuseRefresh = true
            harness.manager.refreshAfterRejection("a1")
            harness.pass(1.seconds)

            assertEquals(3, harness.repository.lost.value.count, "the forget choice did not outlive the first attempt")
        }

    @Test
    fun aFailedDeletionKeepsCounting() =
        journeyTest { harness ->
            harness.signedInWithPending(3)
            harness.auth.script = { route, _ ->
                if (route == AuthFake.DELETE_ACCOUNT) Scripted.Status(503, "unavailable") else null
            }
            val viewModel = harness.accountViewModel { RecordingOutbox(it, harness.log) }

            viewModel.deleteAccount()
            harness.pass(2.seconds)

            assertNotNull(viewModel.state.value.problem)
            assertFalse(viewModel.state.value.signedOut)
            assertEquals("keep", harness.log.last { it == "forget" || it == "keep" })
            harness.auth.refuseRefresh = true
            harness.manager.refreshAfterRejection("a1")
            harness.pass(1.seconds)
            assertEquals(3, harness.repository.lost.value.count)
        }

    // P16 (C2-11): the session is already gone

    @Test
    fun aSessionAlreadyGoneLeavesAtOnceWithNoLogout() =
        journeyTest { harness ->
            harness.signedInAndSynced()
            val viewModel = harness.accountViewModel()
            val trail = trailOf(viewModel)
            harness.manager.signedOut()
            harness.pass(1.seconds)
            harness.clearLogs()

            viewModel.signOut()
            harness.pass(2.seconds)

            assertEquals(0, harness.auth.count(logout), "no logout with no token")
            assertEquals(setOf(null), trail.everyGateWas)
            assertTrue(viewModel.state.value.signedOut)
            assertFalse(viewModel.state.value.busy)
        }

    // P17 (C2-12, D3): a logout the server refuses

    @Test
    fun aRefusedLogoutStillLeavesWhateverTheStatusAndThePath() =
        journeyTest { harness ->
            val statuses = listOf(400, 401, 403, 429)
            var game = 0L
            statuses.forEach { status ->
                listOf(NO_CHANGES, SAVED_FIRST, ANYWAY).forEach { path ->
                    harness.goOnline()
                    harness.signInReal()
                    harness.settle()
                    harness.pass(PAST_DEBOUNCE)
                    if (path != NO_CHANGES) {
                        harness.goOffline()
                        // A game of its own each time: a status the server already holds is no change.
                        game += 1
                        harness.repository.readGame(game)
                        harness.repository.setStatus(game, LibraryStatus.Playing)
                        harness.pass(3.seconds)
                    }
                    if (path == SAVED_FIRST) harness.goOnline()
                    harness.auth.script = { route, _ ->
                        if (route == logout) Scripted.Status(status, "refused") else null
                    }
                    harness.log.clear()
                    val viewModel = harness.accountViewModel { RecordingOutbox(it, harness.log) }

                    viewModel.signOut()
                    harness.pass(NOT_SAVED_AFTER)
                    if (path == ANYWAY) viewModel.signOutAnyway()
                    harness.pass(3.seconds)

                    val where = "status $status, $path"
                    assertTrue(viewModel.state.value.signedOut, "$where: the account page leaves")
                    assertEquals(AuthState.SignedOut, harness.manager.state.value, "$where: the session is forgotten")
                    assertFalse(viewModel.state.value.busy, where)
                    if (path == ANYWAY) {
                        assertEquals("keep", harness.log.last { it == "forget" || it == "keep" }, where)
                        assertEquals(0, harness.repository.lost.value.count, where)
                    }
                    harness.repository.acknowledgeLost()
                }
            }
        }

    // P18 (C2-16): the app is closed while signing out

    @Test
    fun aClosedAppKeepsItsChanges() =
        journeyTest { harness ->
            harness.signedInWithPending(1)
            harness.goOnline()
            val held = harness.holdAfterApply("POST sync", 1)
            val viewModel = harness.accountViewModel { RecordingOutbox(it, harness.log) }
            viewModel.signOut()
            harness.pass(2.seconds)
            assertIs<SignOutGate.Saving>(viewModel.state.value.signOutGate)

            harness.stop()
            held.complete(Unit)
            harness.goOffline()
            harness.start()
            harness.pass(2.seconds)

            assertEquals(AuthState.SignedIn("user-a"), harness.manager.state.value)
            assertEquals(1, harness.repository.pending.value, "the change whose answer never came is still pending")
            assertEquals(0, harness.repository.lost.value.count)
            assertTrue(harness.files.exists())
            assertEquals(0, harness.auth.count(logout))
            assertFalse("forget" in harness.log)
        }

    @Test
    fun leavingTheScreenWhileSavingKeepsTheSessionAndTheChanges() =
        journeyTest { harness ->
            harness.signedInWithPending(2)
            harness.goOnline()
            val held = harness.hold("POST sync", 1)
            val viewModel = harness.accountViewModel { RecordingOutbox(it, harness.log) }
            viewModel.signOut()
            harness.pass(2.seconds)

            viewModel.viewModelScope.cancel()
            held.complete(Unit)
            harness.pass(3.seconds)

            assertEquals(0, harness.auth.count(logout))
            assertFalse("forget" in harness.log)
            assertEquals(AuthState.SignedIn("user-a"), harness.manager.state.value)
            assertTrue(harness.files.exists())
        }

    // P20 (C2-9): the next account sees nothing of the last

    @Test
    fun theNextAccountSeesNothingOfTheLast() =
        journeyTest { harness ->
            harness.signedInWithPending(3)
            harness.auth.refuseRefresh = true
            harness.manager.refreshAfterRejection("a1")
            harness.pass(1.seconds)
            assertEquals(3, harness.repository.lost.value.count)

            harness.repository.acknowledgeLost()
            harness.auth.refuseRefresh = false
            harness.signInReal("user-b")
            harness.settle()
            harness.pass(PAST_DEBOUNCE)

            assertEquals(0, harness.repository.lost.value.count)
            assertEquals(0, harness.repository.pending.value)
            assertEquals("user-b", harness.repository.memory.value.userId)
            assertEquals(0, harness.pendingRows().size)
            assertEquals(
                0,
                harness.repository.memory.value.summary
                    ?.collectionTotal ?: 0,
            )
            assertTrue(
                harness.repository.memory.value.games
                    .isEmpty(),
            )
        }

    private companion object {
        /** Past the 10 seconds a sign-out waits for a server it cannot reach. */
        val NOT_SAVED_AFTER = 11.seconds
        const val NO_CHANGES = "no changes"
        const val SAVED_FIRST = "changes saved first"
        const val ANYWAY = "signing out anyway"
    }
}
