// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.ui.account.SignOutGate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A change the server refuses while a sign-out sends it is said before the session ends and clears its notice. */
class SignOutRefusalJourneyTest {
    /**
     * A note saved with no connection for a game another device then removed, and the connection back where
     * [comesOnline]. Any game in [alsoAdds] is added with no connection too, and the server puts its add off.
     */
    private suspend fun Harness.noteForAGameRemovedElsewhere(
        alsoAdds: Long? = null,
        comesOnline: Boolean = true,
    ) {
        backend.serverSetStatus(5, "playing")
        signedInAndSynced()
        repository.readGame(5)
        goOffline()
        pass(3.seconds)
        save(5, LibraryEntryChange(notes = text("Mine")))
        pass(3.seconds)
        if (alsoAdds != null) {
            repository.setStatus(alsoAdds, LibraryStatus.Backlog)
            backend.outcome = { change -> ("deferred" to null).takeIf { change.igdbGameId == alsoAdds } }
            pass(3.seconds)
        }
        backend.serverRemove(5)
        clearLogs()
        if (comesOnline) goOnline()
    }

    @Test
    fun aRefusedNoteIsSaidBeforeTheSignOutEnds() =
        journeyTest { harness ->
            harness.noteForAGameRemovedElsewhere()
            val viewModel = harness.accountViewModel()

            viewModel.signOut()
            harness.pass(3.seconds)

            assertEquals(REFUSED, viewModel.state.value.signOutGate)
            assertEquals(0, harness.auth.count(AuthFake.LOGOUT))

            viewModel.signOutAnyway()
            harness.pass(2.seconds)
            assertEquals(1, harness.auth.count(AuthFake.LOGOUT))
            assertTrue(viewModel.state.value.signedOut)
            assertEquals(0, harness.repository.lost.value.count)
        }

    @Test
    fun aRefusedNoteWhoseNoticeIsStillUpIsSaidBeforeTheSignOutEnds() =
        journeyTest { harness ->
            harness.noteForAGameRemovedElsewhere()
            // The app's own sync is refused first, and the sign-out follows while its notice shows.
            harness.pass(30.seconds)
            assertEquals(0, harness.repository.pending.value)
            assertNotNull(harness.repository.notice.value)
            val viewModel = harness.accountViewModel()

            viewModel.signOut()
            harness.pass(3.seconds)

            assertEquals(REFUSED, viewModel.state.value.signOutGate)
        }

    @Test
    fun aRefusedNoteWhoseNoticeWasClosedDoesNotHoldTheSignOut() =
        journeyTest { harness ->
            harness.noteForAGameRemovedElsewhere()
            harness.pass(30.seconds)
            harness.repository.dismiss(assertNotNull(harness.repository.notice.value).id)
            val viewModel = harness.accountViewModel()

            viewModel.signOut()
            harness.pass(3.seconds)

            assertNull(viewModel.state.value.signOutGate)
            assertTrue(viewModel.state.value.signedOut)
        }

    @Test
    fun aRefusalIsSaidBesideWhatStillWaitsAndStillAfterThatIsSent() =
        journeyTest { harness ->
            harness.noteForAGameRemovedElsewhere(alsoAdds = 6)
            val viewModel = harness.accountViewModel()

            viewModel.signOut()
            harness.pass(3.seconds)
            assertEquals(ONE_WAITS_AND_ONE_WAS_REFUSED, viewModel.state.value.signOutGate)

            // The notice closes by itself behind the dialog, and another try still counts one.
            harness.repository.notice.value
                ?.let { harness.repository.dismiss(it.id) }
            viewModel.retrySignOutSave()
            harness.pass(3.seconds)
            assertEquals(ONE_WAITS_AND_ONE_WAS_REFUSED, viewModel.state.value.signOutGate)

            harness.backend.outcome = { null }
            harness.pass(1.hours)
            if (harness.repository.pending.value > 0) viewModel.retrySignOutSave()
            harness.pass(1.minutes)

            assertEquals(0, harness.repository.pending.value)
            assertEquals(REFUSED, viewModel.state.value.signOutGate)
            assertEquals(0, harness.auth.count(AuthFake.LOGOUT))
        }

    @Test
    fun aRefusalByTheAppsOwnSyncReachesADialogThatIsWaiting() =
        journeyTest { harness ->
            harness.noteForAGameRemovedElsewhere(alsoAdds = 6, comesOnline = false)
            val viewModel = harness.accountViewModel()
            viewModel.signOut()
            harness.pass(15.seconds)
            assertEquals(
                SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false),
                viewModel.state.value.signOutGate,
            )

            harness.goOnline()
            harness.pass(1.minutes)

            assertEquals(ONE_WAITS_AND_ONE_WAS_REFUSED, viewModel.state.value.signOutGate)
        }

    @Test
    fun aRefusalARunHasNotReportedYetIsSaidThoughNothingWaits() =
        journeyTest { harness ->
            harness.backend.serverSetStatus(6, "playing")
            harness.noteForAGameRemovedElsewhere(comesOnline = false)
            // The app's own sync sends the note, is refused, and stays in the pull that follows.
            val feed = CompletableDeferred<Unit>()
            harness.backend.gate = { route, _ -> if (route == "GET changes") feed.await() }
            harness.goOnline()
            harness.pass(3.seconds)
            // A change made and taken back counts the queue again, which is empty.
            harness.repository.setStatus(6, LibraryStatus.Completed)
            harness.settle()
            harness.repository.setStatus(6, LibraryStatus.Playing)
            harness.settle()
            assertEquals(0, harness.repository.pending.value)
            val viewModel = harness.accountViewModel()

            viewModel.signOut()
            harness.pass(3.seconds)

            assertEquals(REFUSED, viewModel.state.value.signOutGate)
            assertEquals(0, harness.auth.count(AuthFake.LOGOUT))
        }

    @Test
    fun theRefusalShowsByTheTimeNothingWaits() =
        journeyTest { harness ->
            harness.noteForAGameRemovedElsewhere()
            var shown: LibraryNoticeContent? = null
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                harness.repository.pending.first { it == 0 }
                shown =
                    harness.repository.notice.value
                        ?.content
            }

            harness.pass(1.minutes)

            assertEquals(0, harness.repository.pending.value)
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.ChangeNotSaved), shown)
        }

    @Test
    fun aSessionThatEndsAsNothingWaitsGetsNoRefusalAfterIt() =
        journeyTest { harness ->
            harness.noteForAGameRemovedElsewhere()
            var ended = false
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                harness.repository.pending.first { it == 0 }
                ended = true
                harness.repository.sessionEnded()
            }

            harness.pass(1.minutes)

            assertTrue(ended)
            assertNull(harness.repository.notice.value)
        }

    private companion object {
        /** The dialog for a change the server refused: nothing is left to send. */
        val REFUSED = SignOutGate.NotSaved(0, LibraryFailure.Other, everywhere = false)

        val ONE_WAITS_AND_ONE_WAS_REFUSED =
            SignOutGate.NotSaved(1, LibraryFailure.ChangeNotSaved, everywhere = false)
    }
}
