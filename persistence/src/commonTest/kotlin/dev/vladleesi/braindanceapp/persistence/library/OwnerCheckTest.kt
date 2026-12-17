// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OwnerCheckTest {
    @Test
    fun aDatabaseOfAnotherAccountIsWipedBeforeAnyReadIsAnswered() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync("user-a")
            harness.goOffline()
            harness.repository.readGame(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(3.seconds())
            assertEquals(2, harness.inspect { db, _, _ -> db.entries().countOnShelves() })

            // The app is closed, and another account is signed in when it opens again.
            harness.stop()
            harness.backend.serverRemove(1)
            harness.backend.serverSetStatus(9, "backlog")
            harness.goOnline()
            harness.sessions.value = AuthState.SignedIn("user-b")
            harness.start()

            val ids =
                harness.repository
                    .page()
                    .value()
                    .items
                    .map { it.gameId }

            assertEquals(listOf(9L), ids, "nothing of the first account's library is shown")
            assertNull(harness.entry(5))
            assertEquals("user-b", harness.syncState().ownerUserId)
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun theSameAccountKeepsItsDatabaseAndItsPendingChanges() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync("user-a")
            harness.goOffline()
            harness.repository.readGame(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.pass(3.seconds())
            harness.stop()

            harness.start()
            harness.settle()

            assertEquals(1, harness.pendingRows().size)
            assertEquals(
                2,
                harness.repository
                    .page()
                    .value()
                    .total,
            )
        }

    private fun Int.seconds() = kotlin.time.Duration.parse("${this}s")
}
