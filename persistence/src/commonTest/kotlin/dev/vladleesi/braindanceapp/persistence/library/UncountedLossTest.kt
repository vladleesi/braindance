// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.sqlite.SQLiteException
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LostChanges
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What the player is told when a session ends and the changes pending on this device cannot be counted (C5-16, rows
 * W1 to W7 of the wipe table). A count that is known says how many. A count that nobody can make says so, because a
 * number would understate the loss, and silence would hide it.
 */
class UncountedLossTest {
    private val unreadable = SQLiteException("Error code: 10, message: disk I/O error")

    private fun flakyTest(body: suspend TestScope.(Harness, FlakyDatabaseFiles) -> Unit): TestResult =
        runTest {
            val files = FlakyDatabaseFiles()
            val harness = Harness(this, files = files)
            try {
                body(harness, files)
            } finally {
                harness.cleanUp()
            }
        }

    /** Two changes pending in the database, with the process then ended and the file left in place. */
    private suspend fun Harness.withTwoPendingThenStop() {
        signInAndSync()
        goOffline()
        repository.readGame(1)
        repository.readGame(2)
        repository.setStatus(1, LibraryStatus.Playing)
        repository.setStatus(2, LibraryStatus.Playing)
        settle()
        stop()
    }

    @Test
    fun aSessionThatEndsWhileTheCopyCannotBeReadIsNotCountedAndSaysSo() =
        flakyTest { harness, files ->
            harness.withTwoPendingThenStop()
            files.failure = unreadable
            harness.start()
            harness.settle()
            assertTrue(files.exists())

            harness.signOut()
            harness.settle()

            assertEquals(LostChanges(count = 0, uncounted = true), harness.repository.lost.value)
            assertFalse(files.exists(), "the copy is deleted all the same")
        }

    @Test
    fun aStartWithNobodySignedInAndACopyThatCannotBeReadSaysSoToo() =
        flakyTest { harness, files ->
            harness.withTwoPendingThenStop()
            files.failure = unreadable
            harness.sessions.value = AuthState.SignedOut

            harness.start()
            harness.settle()

            assertEquals(LostChanges(count = 0, uncounted = true), harness.repository.lost.value)
            assertFalse(files.exists())
        }

    @Test
    fun aStartWithNobodySignedInAndACopyThatCanBeReadCountsIt() =
        flakyTest { harness, files ->
            harness.withTwoPendingThenStop()
            harness.sessions.value = AuthState.SignedOut

            harness.start()
            harness.settle()

            assertEquals(LostChanges(count = 2), harness.repository.lost.value)
            assertFalse(files.exists())
        }

    @Test
    fun aSessionThatEndsWithNoCopyOnTheDeviceLosesNothingAndSaysNothing() =
        flakyTest { harness, files ->
            harness.sessions.value = AuthState.SignedOut

            harness.start()
            harness.settle()

            assertEquals(LostChanges.None, harness.repository.lost.value)
            assertFalse(files.exists())
        }

    @Test
    fun theWritesSkippedByTheSessionEndStillCountWhenThereIsNoCopy() =
        flakyTest { harness, _ ->
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.repository.readGame(2)
            harness.settle()
            harness.goOffline()
            // Queued, and skipped because the session ends before the actor stores them.
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.repository.setStatus(2, LibraryStatus.Playing)
            harness.signIn("user-b")
            harness.settle()

            assertEquals(LostChanges(count = 2), harness.repository.lost.value)
        }

    @Test
    fun signOutAnywayNeverTellsThePlayerAnythingWhateverTheStateOfTheCopy() =
        flakyTest { harness, files ->
            harness.withTwoPendingThenStop()
            files.failure = unreadable
            harness.start()
            harness.settle()

            harness.repository.forgetPendingOnSessionEnd()
            harness.signOut()
            harness.settle()

            assertEquals(LostChanges.None, harness.repository.lost.value, "the player chose to lose them")
            assertFalse(files.exists())
        }

    @Test
    fun aCopyThatCannotBeDeletedStillTellsThePlayerWhatWasLost() =
        flakyTest { harness, files ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.readGame(1)
            harness.repository.readGame(2)
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.repository.setStatus(2, LibraryStatus.Playing)
            harness.settle()
            files.deleteFailure = IllegalStateException("A database file could not be deleted.")

            harness.signOut()
            harness.settle()

            assertEquals(
                LostChanges(count = 2),
                harness.repository.lost.value,
                "the notice does not wait for the files",
            )
            assertTrue(files.exists(), "the file is still there")
            assertFalse(harness.repository.closed, "and the repository goes on")
            files.deleteFailure = null
        }
}
