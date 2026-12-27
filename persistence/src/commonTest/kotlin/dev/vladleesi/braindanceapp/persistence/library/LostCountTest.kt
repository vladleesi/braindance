// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

/** What a session that ends with work waiting counts as lost, and what the next account sees (decision L3). */
class LostCountTest {
    @Test
    fun writesQueuedButNotYetStoredWhenTheSessionEndsAreCountedWithTheStoredOnes() =
        harnessTest { harness ->
            harness.signInAndSync()
            (1L..3L).forEach { harness.repository.readGame(it) }
            harness.settle()
            harness.goOffline()
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.settle()
            // Two more are queued and the session ends before the actor stores them.
            harness.repository.setStatus(2, LibraryStatus.Playing)
            harness.repository.setStatus(3, LibraryStatus.Playing)
            harness.signIn("user-b")
            harness.settle()

            assertEquals(3, harness.repository.lost.value.count)
            assertEquals(0, harness.pendingRows().size, "the other account starts clean")
            assertNull(harness.entry(2))
            assertNull(harness.entry(3))
            assertNull(harness.failure())
            assertEquals("user-b", harness.repository.memory.value.userId)
        }

    @Test
    fun aPushThatWasAppliedBeforeAUnauthorizedPullIsNotCountedAsLost() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.backend.script = { route, _ -> if (route == "GET changes") Scripted.Status(401) else null }
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(LONG_WAIT / 20)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries(), "the push was applied")
            assertEquals(1, harness.sessionsEnded, "and the pull ended the session")
            assertEquals(0, harness.repository.lost.value.count)
        }

    @Test
    fun aPendingChangeAtASessionEndIsCountedOnce() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(3.seconds)

            harness.signOut()
            harness.settle()

            assertEquals(1, harness.repository.lost.value.count)
        }
}
