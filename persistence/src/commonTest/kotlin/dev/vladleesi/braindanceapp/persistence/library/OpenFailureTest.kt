// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LostChanges
import dev.vladleesi.braindanceapp.data.repository.LibraryFailure
import dev.vladleesi.braindanceapp.data.repository.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.LibraryReadFailure
import dev.vladleesi.braindanceapp.persistence.DatabaseFiles
import dev.vladleesi.braindanceapp.persistence.newTestDatabaseFiles
import dev.vladleesi.braindanceapp.persistence.overwriteWithGarbage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Database files whose next opens fail with [failure], as a full disk or a locked device would, or wait for [hold],
 * as a slow disk would. [opens] counts the opens that were tried, failed or not.
 */
internal class FlakyDatabaseFiles(
    private val inner: DatabaseFiles = newTestDatabaseFiles(),
) : DatabaseFiles by inner {
    var failure: Throwable? = null

    /** While set, an open waits for it to complete before it goes on. */
    var hold: CompletableDeferred<Unit>? = null

    var opens = 0
        private set

    /** While set, deleting the files throws it, as a file that cannot be removed would. Nothing is deleted. */
    var deleteFailure: Throwable? = null

    override fun deleteAll() {
        deleteFailure?.let { throw it }
        inner.deleteAll()
    }

    override fun builder(): RoomDatabase.Builder<dev.vladleesi.braindanceapp.persistence.BraindanceDatabase> =
        inner.builder().addCallback(
            object : RoomDatabase.Callback() {
                override suspend fun onOpen(connection: SQLiteConnection) {
                    opens += 1
                    hold?.await()
                    failure?.let { throw it }
                }
            },
        )
}

/**
 * A database that cannot be opened is deleted only when it is damaged or another account's. Anything else, such as a
 * full disk, may pass, and the player's pending changes in the files must still be there when it does (decision L1).
 */
class OpenFailureTest {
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

    @Test
    fun aDiskThatIsFullKeepsTheFilesAndThePendingChangesAndTheNextTryAdopts() =
        flakyTest { harness, files ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.readGame(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            harness.stop()

            files.failure = SQLiteException("Error code: 13, message: database or disk is full")
            harness.start()
            harness.settle()

            assertEquals(LibraryRead.Failed(LibraryReadFailure.Unreadable), harness.repository.page())
            assertTrue(files.exists(), "the files stay")
            files.failure = null
            harness.goOnline()
            harness.repository.foreground()
            harness.pass(kotlin.time.Duration.parse("2m"))

            assertNull(harness.pendingEntry(5), "adopted after the retry, and the change was sent")
            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(0, harness.repository.lost.value.count, "nothing was counted as lost")
        }

    /**
     * A write that reaches an account whose database is not open cannot be stored. It is refused where the player sees
     * it, never dropped silently, and it is not counted as lost at the next sign-out because nothing was kept.
     */
    @Test
    fun aListCreatedWhileTheDatabaseCannotOpenIsRefusedWithANoticeAndNotLostSilently() =
        flakyTest { harness, files ->
            harness.signInAndSync()
            harness.stop()
            files.failure = SQLiteException("Error code: 13, message: database or disk is full")
            harness.start()
            harness.settle()

            val id = harness.repository.createList("Mine", null)
            harness.settle()

            assertEquals(
                LibraryNoticeContent.Failed(LibraryFailure.Other),
                harness.repository.notice.value
                    ?.content,
            )
            assertEquals(0, harness.repository.pending.value, "nothing waits that was not stored")
            assertEquals(
                false,
                harness.repository.memory.value.summary
                    ?.lists
                    .orEmpty()
                    .any { it.id == id },
                "a list that was never stored does not show: memory is edited only for an adopted account",
            )
            assertEquals(LibraryRead.Failed(LibraryReadFailure.Unreadable), harness.repository.page())

            files.failure = null
            harness.goOnline()
            harness.repository.foreground()
            harness.pass(kotlin.time.Duration.parse("2m"))

            assertNull(harness.list(id), "the refused list was not made behind the player's back")
            assertEquals(false, harness.backend.listExists(id))
            assertEquals(true, harness.repository.page() is LibraryRead.Value<*>, "the next try adopted the account")
            harness.signOut()
            harness.settle()
            assertEquals(0, harness.repository.lost.value.count, "a refused write is not a lost one")
        }

    @Test
    fun aRefusedWriteAsksToAdoptTheAccountAgainAndTheDiskThatRecoveredIsUsed() =
        flakyTest { harness, files ->
            harness.signInAndSync()
            harness.stop()
            files.failure = SQLiteException("Error code: 13, message: database or disk is full")
            harness.start()
            harness.settle()
            assertNull(harness.repository.memory.value.userId, "the account was not adopted")

            // Space comes back. Nobody reads or comes to the front: only the refused write can ask again.
            files.failure = null
            harness.repository.createList("Mine", null)
            harness.settle()

            assertEquals("user-a", harness.repository.memory.value.userId, "the refused write asked for adoption again")
        }

    /**
     * An undone removal is a write like any other: with no database open it is refused with a notice, not skipped in
     * silence, and the account is asked to be adopted again. The player cannot undo into a closed store, since undoing
     * reads the game first, so the command is delivered to the repository directly (C2 review R9, NF7).
     */
    @Test
    fun anUndoneRemovalThatReachesAStoreNotOpenIsRefusedWithANotice() =
        flakyTest { harness, files ->
            harness.signInAndSync()
            harness.stop()
            files.failure = SQLiteException("Error code: 13, message: database or disk is full")
            harness.start()
            harness.settle()
            assertNull(harness.repository.memory.value.userId, "the account was not adopted")

            files.failure = null
            harness.repository.restoreAt(harness.repository.currentEpoch, 5, LibraryStatus.Playing)
            harness.settle()

            assertEquals(
                LibraryNoticeContent.Failed(LibraryFailure.Other),
                harness.repository.notice.value
                    ?.content,
            )
            assertEquals(0, harness.repository.pending.value, "nothing waits that was not stored")
            assertEquals(0, harness.repository.lost.value.count)
            assertEquals("user-a", harness.repository.memory.value.userId, "the refusal asked for adoption again")
        }

    /**
     * Only a file that is damaged is deleted. A device that is busy, a disk that fails to read, and a file that cannot
     * be opened now all pass, and what the player has not sent yet must be there when they do (C5-36, F-P1).
     */
    @Test
    fun anOpenThatFailsForAnyReasonButDamageKeepsTheFilesAndTheChanges() {
        listOf(
            "Error code: 5, message: database is locked",
            "Error code: 10, message: disk I/O error",
            "Error code: 14, message: unable to open database file",
            "Error code: 8, message: attempt to write a readonly database",
        ).forEach { reason ->
            flakyTest { harness, files ->
                harness.signInAndSync()
                harness.goOffline()
                harness.repository.readGame(5)
                harness.repository.setStatus(5, LibraryStatus.Playing)
                harness.settle()
                harness.stop()
                files.failure = SQLiteException(reason)

                harness.start()
                harness.settle()

                assertEquals(LibraryRead.Failed(LibraryReadFailure.Unreadable), harness.repository.page(), reason)
                assertTrue(files.exists(), "$reason: the files stay")
                assertEquals(LostChanges.None, harness.repository.lost.value, "$reason: nothing is lost yet")
                files.failure = null
                assertEquals(1, harness.inspect { _, store, _ -> store.pendingCount() }, "$reason: the change is there")
            }
        }
    }

    /**
     * The signed-in account's own file is damaged: what was pending in it is gone and nobody can say how much, so the
     * player is told (C5-23, F-B9). Another account's file was counted when its session ended, so it adds no notice.
     */
    @Test
    fun aDamagedFileOfTheSignedInAccountTellsThePlayerTheChangesWereNotSaved() =
        flakyTest { harness, files ->
            harness.signInAndSync()
            harness.stop()
            overwriteWithGarbage(files.path)

            harness.start()
            harness.settle()

            assertEquals(LostChanges(unreadable = true), harness.repository.lost.value)
            harness.repository.acknowledgeLost()
            assertEquals(LostChanges.None, harness.repository.lost.value)
        }

    @Test
    fun aDatabaseOfAnotherAccountIsDeletedWithoutANotice() =
        flakyTest { harness, _ ->
            harness.signInAndSync("user-a")
            harness.stop()
            harness.sessions.value =
                dev.vladleesi.braindanceapp.data.auth.AuthState
                    .SignedIn("user-b")
            harness.start()
            harness.settle()

            assertEquals(LostChanges.None, harness.repository.lost.value)
            assertEquals("user-b", harness.syncState().ownerUserId)
        }

    @Test
    fun aFileThatIsNotADatabaseIsDeletedAndTheFirstSyncStartsAgain() =
        flakyTest { harness, files ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.stop()
            overwriteWithGarbage(files.path)

            harness.start()
            harness.settle()

            assertEquals(
                listOf(1L),
                harness.repository
                    .page()
                    .value()
                    .items
                    .map { it.gameId },
            )
        }

    @Test
    fun aDatabaseOfAnotherAccountIsDeleted() =
        flakyTest { harness, _ ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync("user-a")
            harness.stop()
            harness.backend.serverSetStatus(2, "playing")
            harness.sessions.value =
                dev.vladleesi.braindanceapp.data.auth.AuthState
                    .SignedIn("user-b")
            harness.start()
            harness.settle()

            assertEquals("user-b", harness.syncState().ownerUserId)
        }

    @Test
    fun theCodeOfSqliteIsReadFromItsMessageAnywhereInTheCauseChain() {
        val corrupt = IllegalStateException("could not open", SQLiteException("Error code: 11, message: malformed"))
        val notADatabase = RuntimeException("x", SQLiteException("Error code: 26, message: file is not a database"))
        val extended = SQLiteException("Error code: 267, message: corrupt in a way with extended bits")
        assertEquals(11, sqliteCode(corrupt))
        assertTrue(isCorruption(corrupt))
        assertTrue(isCorruption(notADatabase))
        assertTrue(isCorruption(extended), "267 is SQLITE_CORRUPT with an extended code in the high bits")
        listOf(
            "Error code: 13, message: database or disk is full",
            "Error code: 5, message: database is locked",
            "Error code: 10, message: disk I/O error",
            "Error code: 14, message: unable to open database file",
            "Error code: 8, message: attempt to write a readonly database",
        ).forEach { assertFalse(isCorruption(SQLiteException(it)), it) }
        assertFalse(isCorruption(RuntimeException("no code at all")))
        assertNull(sqliteCode(RuntimeException("no code at all")))
        assertNotNull(sqliteCode(SQLiteException("Error code: 5, message: busy")))
    }
}
