// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FirstSyncCostTest {
    @Test
    fun aFirstSyncAtTheCapsUsesAtMostTwentyTwoRequests() =
        harnessTest { harness ->
            harness.seedAtCaps()

            harness.signInAndSync()

            val requests = harness.backend.requests.size
            println(
                "PERSISTENCE-COST first sync at the caps: $requests requests (${harness.backend.count(
                    "GET changes",
                )} pages)",
            )
            assertTrue(requests <= 22, "$requests requests: ${harness.backend.requests.groupingBy { it }.eachCount()}")
            assertEquals(true, harness.syncState().firstSyncDone)
            assertEquals(5_000, harness.inspect { db, _, _ -> db.entries().countOnShelves() })
            assertEquals(5_000, harness.inspect { db, _, _ -> db.listItemCounts().countInAllLists() })
        }

    @Test
    fun aFirstSyncAtTheCapsWithAThousandRemovalsKeptUsesAtMostTwentyFourRequests() =
        harnessTest { harness ->
            harness.seedAtCaps()
            // The server keeps a thousand removals, and a walk from the start now delivers them too.
            (10_001L..11_000L).forEach {
                harness.backend.serverSetStatus(it, "backlog")
                harness.backend.serverRemove(it)
            }
            assertEquals(1_000, harness.backend.tombstones())

            harness.signInAndSync()

            val requests = harness.backend.requests.size
            // 10,050 live rows and 1,000 removals are 11,050 rows, 23 pages of 500, and the overview asks once more.
            assertTrue(requests <= 24, "$requests requests: ${harness.backend.requests.groupingBy { it }.eachCount()}")
            assertEquals(true, harness.syncState().firstSyncDone)
            assertEquals(5_000, harness.inspect { db, _, _ -> db.entries().countOnShelves() })
        }
}
