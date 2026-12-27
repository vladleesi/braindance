// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class FirstSyncGateTest {
    @Test
    fun aReadWaitsForTheFirstSync() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(5, "playing")
            val held = CompletableDeferred<Unit>()
            harness.backend.gate = { route, _ -> if (route == "GET changes") held.await() }
            harness.signIn()

            val read = async { harness.repository.page() }
            harness.pass(3.seconds)
            assertFalse(read.isCompleted, "the first sync has not answered")

            held.complete(Unit)
            harness.pass(1.seconds)

            assertTrue(read.isCompleted)
            assertEquals(1, read.await().value().total)
        }

    @Test
    fun aFirstSyncThatFailsOfflineGivesANetworkFailureAndTheNextReadTriesAgain() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(5, "playing")
            harness.goOffline()
            harness.signIn()

            assertEquals(LibraryRead.Failed(LibraryReadFailure.Network), harness.repository.page())

            harness.goOnline()
            val again = harness.repository.page()

            assertEquals(1, again.value().total)
        }

    @Test
    fun readsAfterTheFirstSyncNeverTouchTheNetwork() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(5, "playing")
            harness.signInAndSync()
            harness.goOffline()
            val requests = harness.backend.requests.size

            repeat(3) {
                assertEquals(
                    1,
                    harness.repository
                        .page()
                        .value()
                        .total,
                )
            }

            assertEquals(requests, harness.backend.requests.size)
        }
}
