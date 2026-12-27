// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.client.HttpClient
import io.ktor.client.plugins.defaultRequest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * What the library's remote makes of a device that has no way to the server, on the engine the app uses on iOS
 * (C5-37). The default Darwin configuration does not wait for connectivity: a refused or unreachable connection fails
 * at once, and it must come out as [LibraryProblem.Network], which the sync treats as "offline, try again when the
 * network is back", and never as a server failure that keeps its own longer backoff.
 */
class DarwinOfflineMappingTest {
    @Test
    fun aConnectionThatIsRefusedFailsWithinFiveSecondsAsNetworkAndNotAsAServerFailure() =
        runBlocking {
            val client = HttpClient { defaultRequest { url("http://127.0.0.1:1/") } }
            try {
                val started = TimeSource.Monotonic.markNow()

                val failure =
                    withTimeout(10.seconds) { assertFailsWith<LibraryException> { LibraryRemote(client).changes() } }

                assertEquals(LibraryProblem.Network, failure.problem)
                assertTrue(started.elapsedNow().inWholeMilliseconds < 5_000, "failed after ${started.elapsedNow()}")
            } finally {
                client.close()
            }
        }

    @Test
    fun theSameHoldsForASyncRequest() =
        runBlocking {
            val client = HttpClient { defaultRequest { url("http://127.0.0.1:1/") } }
            try {
                val failure =
                    withTimeout(10.seconds) {
                        assertFailsWith<LibraryException> {
                            LibraryRemote(
                                client,
                            ).sync(listOf(SyncChange(igdbGameId = 1, modifiedAt = "2026-12-01T10:00:00Z")))
                        }
                    }

                assertEquals(LibraryProblem.Network, failure.problem)
            } finally {
                client.close()
            }
        }
}
