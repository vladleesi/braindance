// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * The count the offline line shows follows what is waiting now. It is not the count taken when the run failed, which
 * a change made after that, or one that the next run sent, would leave wrong until the next failure.
 */
class LiveStatusCountTest {
    @Test
    fun theOfflineCountGrowsWithAChangeMadeAfterTheFailedRun() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.readGames(5, 6)
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(LONG_WAIT)
            assertEquals(SyncStatus.Offline(1), harness.repository.status.value)

            harness.repository.setStatus(6, LibraryStatus.Backlog)
            harness.settle()

            assertEquals(SyncStatus.Offline(2), harness.repository.status.value, "before any other run could count")
        }

    @Test
    fun aFailedStatusFollowsTheCountToo() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.readGames(5, 6)
            harness.backend.script = { _, _ -> Scripted.Status(500) }
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(LONG_WAIT)
            val failed = assertIs<SyncStatus.Failed>(harness.repository.status.value)
            assertEquals(1, failed.pending)

            harness.repository.setStatus(6, LibraryStatus.Backlog)
            harness.settle()

            assertEquals(2, assertIs<SyncStatus.Failed>(harness.repository.status.value).pending)
        }

    private suspend fun Harness.readGames(vararg gameIds: Long) = gameIds.forEach { repository.readGame(it) }
}
