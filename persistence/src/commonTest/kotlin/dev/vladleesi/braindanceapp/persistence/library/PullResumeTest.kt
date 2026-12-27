// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class PullResumeTest {
    @Test
    fun aPageThatFailsToApplyLeavesTheCursorAtThePageBefore() =
        harnessTest { harness ->
            (1L..600L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.backend.serverBreakList(LIST_A)

            harness.signIn()
            harness.settle()

            val state = harness.syncState()
            assertEquals(
                500L,
                harness.backend.positionOf(state.cursor),
                "the second page broke the contract, so its cursor was not kept",
            )
            assertEquals(500, harness.inspect { db, _, _ -> db.entries().countOnShelves() })
            assertEquals(null, harness.game(501), "nothing of the failed page was written")
            assertEquals(false, state.firstSyncDone)
            val read = harness.repository.page()
            assertEquals(LibraryRead.Failed(LibraryReadFailure.Unreadable), read)
        }

    @Test
    fun theNextRunResumesAtTheFailedPageWithNoDuplicates() =
        harnessTest { harness ->
            (1L..600L).forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.backend.serverBreakList(LIST_A)
            harness.signIn()
            harness.settle()
            val before = harness.backend.count("GET changes")

            harness.backend.serverMendList(LIST_A, "Mine")
            harness.pass(LONG_WAIT / 4)

            val after = harness.backend.count("GET changes")
            assertEquals(1, after - before, "it asked for the changes after the last good cursor, once")
            assertEquals(600, harness.inspect { db, _, _ -> db.entries().countOnShelves() })
            assertNotNull(harness.list(LIST_A))
            assertEquals(true, harness.syncState().firstSyncDone)
            assertEquals(
                600,
                harness.repository
                    .page()
                    .value()
                    .total,
            )
        }
}
