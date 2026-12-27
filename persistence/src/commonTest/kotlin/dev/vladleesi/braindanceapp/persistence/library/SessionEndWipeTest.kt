// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.DatesCurrentFrom
import dev.vladleesi.braindanceapp.data.library.LibraryMemory
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.persistence.DATABASE_FILE_SUFFIXES
import dev.vladleesi.braindanceapp.persistence.createEmptyFile
import dev.vladleesi.braindanceapp.persistence.fileExists
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class SessionEndWipeTest {
    @Test
    fun endingASessionEmptiesMemoryAtOnceAndDeletesEveryDatabaseFile() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.repository.setStatus(1, LibraryStatus.Completed)
            // SQLite may keep any of these next to the database, so each one must go.
            DATABASE_FILE_SUFFIXES.forEach { suffix ->
                if (!fileExists(harness.files.path + suffix)) {
                    createEmptyFile(
                        harness.files.path + suffix,
                    )
                }
            }

            harness.signOut()

            // The memory holds nothing but a mark that every page read before is out of date: the database is gone.
            val memory = harness.repository.memory.value
            assertEquals(
                LibraryMemory.Empty.copy(revision = memory.revision),
                memory.copy(datesCurrentFrom = DatesCurrentFrom.Empty),
            )
            assertTrue(memory.datesCurrentFrom.floor > 0, "pages read before the sign-out lose their dates")
            assertNull(harness.repository.notice.value)
            harness.settle()
            DATABASE_FILE_SUFFIXES.forEach { suffix ->
                assertFalse(
                    fileExists(harness.files.path + suffix),
                    "database${suffix.ifEmpty { " file" }} was left behind",
                )
            }
            assertFalse(harness.files.exists())
            assertEquals(LibraryRead.Failed(LibraryReadFailure.SignedOut), harness.repository.page())
        }

    @Test
    fun changesThatNeverReachedTheServerAreCountedAsLost() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.readGame(1)
            harness.repository.readGame(2)
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.repository.setStatus(2, LibraryStatus.Playing)
            harness.pass(3.seconds)

            harness.signOut()
            harness.settle()

            assertEquals(2, harness.repository.lost.value.count)
            harness.repository.acknowledgeLost()
            assertEquals(0, harness.repository.lost.value.count)
        }

    @Test
    fun endingTheSessionTwiceCountsNothingTheSecondTime() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.readGame(1)
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.pass(3.seconds)

            harness.signOut()
            harness.settle()
            harness.repository.sessionEnded()
            harness.settle()

            assertEquals(1, harness.repository.lost.value.count)
        }

    @Test
    fun aSignOutThePlayerAcceptedLosesNothingToCount() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.readGame(1)
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.pass(3.seconds)

            harness.repository.forgetPendingOnSessionEnd()
            harness.signOut()
            harness.settle()

            assertEquals(0, harness.repository.lost.value.count)
            assertFalse(harness.files.exists())
        }

    @Test
    fun aSignOutThatDidNotHappenCountsAgain() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.readGame(1)
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.pass(3.seconds)

            harness.repository.forgetPendingOnSessionEnd()
            harness.repository.keepCountingPending()
            harness.signOut()
            harness.settle()

            assertEquals(1, harness.repository.lost.value.count)
        }

    @Test
    fun aDatabaseLeftBehindWhenTheAppStartsSignedOutIsDeletedAndItsChangesCounted() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.readGame(1)
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.pass(3.seconds)
            harness.stop()
            assertTrue(harness.files.exists())

            harness.sessions.value = AuthState.SignedOut
            harness.start()
            harness.settle()

            assertEquals(1, harness.repository.lost.value.count)
            assertFalse(harness.files.exists())
        }
}
