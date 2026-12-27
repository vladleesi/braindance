// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.useWriterConnection
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.persistence.overwriteWithGarbage
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

/** A full disk and a damaged file: the player's view goes back to what is stored, or the copy starts over. */
class StorageFailureTest {
    @Test
    fun aWriteTheDatabaseCannotStoreIsTakenBackAndSaysSo() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            // Stands in for SQLITE_FULL: no change can be queued.
            harness.inspect { database, _, _ ->
                database.useWriterConnection { connection ->
                    connection.usePrepared(
                        "CREATE TRIGGER no_room BEFORE INSERT ON pending_changes " +
                            "BEGIN SELECT RAISE(ABORT, 'full'); END",
                    ) { it.step() }
                }
            }

            val summaryBefore = harness.repository.memory.value.summary
            harness.repository.setStatus(5, LibraryStatus.Playing)
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Playing),
                harness.repository.memory.value.games[5]
                    ?.standing,
            )
            harness.pass(2.seconds)

            assertEquals(
                GameStanding.NotInLibrary,
                harness.repository.memory.value.games[5]
                    ?.standing,
            )
            assertEquals(
                LibraryNoticeContent.Failed(LibraryFailure.Other),
                harness.repository.notice.value
                    ?.content,
            )
            assertNull(harness.entry(5))
            assertEquals(0, harness.repository.pending.value)
            assertEquals(summaryBefore, harness.repository.memory.value.summary, "the counts went back with the game")
        }

    @Test
    fun aDatabaseErrorDuringARunEndsTheRunAndIsRetriedWithoutCrashing() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            val held = CompletableDeferred<Unit>()
            harness.backend.gate = { route, index -> if (route == "GET changes" && index == 1) held.await() }
            harness.signIn()
            harness.pass(2.seconds)
            // The database refuses the page when it arrives.
            harness.inspect { database, _, _ ->
                database.useWriterConnection { connection ->
                    connection.usePrepared(
                        "CREATE TRIGGER no_room BEFORE INSERT ON entries BEGIN SELECT RAISE(ABORT, 'full'); END",
                    ) { it.step() }
                }
            }

            held.complete(Unit)
            harness.pass(30.seconds)

            assertEquals(SyncStatus.Failed(LibraryFailure.Other, 0), harness.repository.status.value)
            assertEquals(false, harness.syncState().firstSyncDone)
            assertNull(harness.syncState().cursor, "nothing of the refused page was kept")
        }

    @Test
    fun aDamagedDatabaseFileIsReplacedAndTheFirstSyncStartsAgain() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.stop()
            overwriteWithGarbage(harness.files.path)
            val requests = harness.backend.count("GET changes")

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
            assertEquals(requests + 1, harness.backend.count("GET changes"), "it synced from the start again")
            assertEquals("user-a", harness.syncState().ownerUserId)
        }
}
