// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.SyncChange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * One case for each row of the table of what a failure of the whole `POST /sync` request does (T3). Three changes wait,
 * the server answers the way the row says, and a run the player asked for is made. Rows 1, 2 and 4 are about a change
 * the server refuses on its own, and `PushRefusalTest` follows what becomes of that one. Here the answer refuses the
 * request as such, or the answer is lost, and nothing may be dropped.
 */
class SyncFailureRowsTest {
    private val games = listOf(5L, 6L, 7L)

    private suspend fun Harness.withThreeChanges() {
        signInAndSync()
        games.forEach { repository.readGame(it) }
        goOffline()
        games.forEach { repository.setStatus(it, LibraryStatus.Playing) }
        pass(3.seconds)
        goOnline()
    }

    private suspend fun Harness.assertAllKept(
        row: String,
        marked: Boolean,
    ) {
        assertEquals(games.toSet(), pendingRows().map { it.entityKey.toLong() }.toSet(), "$row: nothing was dropped")
        assertEquals(marked, pendingRows().all { it.sentRevision == it.revision }, "$row: marks")
        assertNull(failure(), "$row: no notice about a change")
    }

    private fun refuseWith(
        row: String,
        refusal: Scripted,
        expected: SyncResult,
        pulled: Boolean,
    ) = harnessTest { harness ->
        harness.withThreeChanges()
        harness.backend.refuseBatch = { refusal }
        val pullsBefore = harness.backend.count("GET changes")

        assertEquals(expected, harness.repository.refreshNow(), row)

        harness.assertAllKept(row, marked = true)
        assertEquals(1, harness.backend.count("POST sync"), "$row: one request")
        assertEquals(pulled, harness.backend.count("GET changes") > pullsBefore, "$row: pull")
    }

    @Test
    fun row3BadRequestKeepsEverythingAndPulls() =
        refuseWith("row 3", Scripted.Status(400, "bad_request"), SyncResult.Failed(LibraryFailure.Other), pulled = true)

    @Test
    fun row3BadRequestWithoutACodeKeepsEverythingAndPulls() =
        refuseWith("row 3 codeless", Scripted.Gateway(400), SyncResult.Failed(LibraryFailure.Other), pulled = true)

    @Test
    fun row5UnsupportedMediaTypeKeepsEverythingAndPulls() =
        refuseWith(
            "row 5",
            Scripted.Status(415, "unsupported_media_type"),
            SyncResult.Failed(LibraryFailure.Other),
            pulled = true,
        )

    @Test
    fun row7OtherClientErrorsKeepEverythingAndPull() {
        listOf(403 to "forbidden", 404 to "not_found", 409 to "conflict", 410 to "gone", 412 to "precondition_failed")
            .forEach { (status, code) ->
                refuseWith(
                    "row 7 $status",
                    Scripted.Status(status, code),
                    SyncResult.Failed(LibraryFailure.Other),
                    true,
                )
            }
    }

    @Test
    fun row7ACursorExpiredAnswerToAPushIsARefusalTooAndStillPulls() =
        refuseWith(
            "row 7 cursor_expired",
            Scripted.Status(410, "cursor_expired"),
            SyncResult.Failed(LibraryFailure.Other),
            pulled = true,
        )

    @Test
    fun row3AnInvalidCursorAnswerToAPushIsNotAChangeCodeAndDropsNothing() =
        refuseWith(
            "row 3 invalid_cursor",
            Scripted.Status(400, "invalid_cursor"),
            SyncResult.Failed(LibraryFailure.Other),
            pulled = true,
        )

    @Test
    fun row8ARateLimitWaitsForRetryAfterAndDoesNotPull() =
        harnessTest { harness ->
            harness.withThreeChanges()
            harness.backend.refuseBatch = { Scripted.Status(429, "rate_limited", retryAfter = 40) }
            val before = harness.backend.count("GET changes")

            assertEquals(SyncResult.Failed(LibraryFailure.TooManyRequests), harness.repository.refreshNow())

            harness.assertAllKept("row 8", marked = true)
            assertEquals(before, harness.backend.count("GET changes"), "row 8: no pull")
            harness.pass(30.seconds)
            assertEquals(1, harness.backend.count("POST sync"), "row 8: nothing before Retry-After ends")
            assertNotNull(harness.pendingRows().firstOrNull())
        }

    @Test
    fun row9AServerErrorIsUnavailableAndDoesNotPull() =
        outage("row 9", Scripted.Status(500, "internal"), LibraryFailure.Unavailable)

    @Test
    fun row10AnUpstreamErrorWithACodeIsUnavailable() {
        outage("row 10 502", Scripted.Status(502, "upstream_unavailable"), LibraryFailure.Unavailable)
        outage("row 10 503", Scripted.Status(503, "unavailable"), LibraryFailure.Unavailable)
    }

    @Test
    fun row11ABusyLibraryWaitsForItsTwoSeconds() =
        harnessTest { harness ->
            harness.withThreeChanges()
            harness.backend.refuseBatch = { Scripted.Status(503, "library_busy", retryAfter = 2) }

            assertEquals(SyncResult.Failed(LibraryFailure.Unavailable), harness.repository.refreshNow())

            harness.assertAllKept("row 11", marked = true)
            harness.backend.refuseBatch = { null }
            harness.pass(LONG_WAIT / 20)
            assertEquals(0, harness.pendingRows().size, "row 11: sent after the wait")
        }

    @Test
    fun row12AGatewayWithoutACodeIsAnOutage() {
        listOf(502, 503, 504).forEach { status ->
            outage("row 12 $status", Scripted.Gateway(status), LibraryFailure.Network)
        }
    }

    @Test
    fun row13ALostConnectionKeepsEverythingMarked() =
        harnessTest { harness ->
            harness.withThreeChanges()
            harness.scriptFrom("POST sync", 1, Scripted.Unreachable)

            assertEquals(SyncResult.Failed(LibraryFailure.Network), harness.repository.refreshNow())

            harness.assertAllKept("row 13", marked = true)
        }

    @Test
    fun row14AnAnswerThatDoesNotParseKeepsEverythingMarked() =
        harnessTest { harness ->
            harness.withThreeChanges()
            harness.scriptFrom("POST sync", 1, Scripted.GarbageAfterApply)

            assertEquals(SyncResult.Failed(LibraryFailure.Other), harness.repository.refreshNow())

            harness.assertAllKept("row 14", marked = true)
            assertEquals(games.toSet(), harness.backend.liveEntries().keys, "the server did apply them")
        }

    @Test
    fun row15ACancelledRunKeepsEverythingMarked() =
        harnessTest(limits = RunLimits(wallTime = 5.seconds)) { harness ->
            harness.withThreeChanges()
            harness.holdAfterApply("POST sync", 1)

            harness.repository.refreshNow()

            harness.assertAllKept("row 15", marked = true)
        }

    @Test
    fun row1ARefusedChangeIsHalvedToAndDroppedAloneWithANotice() =
        harnessTest { harness ->
            harness.withThreeChanges()
            harness.backend.refuseBatch =
                { batch -> if (batch.hasGame(6)) Scripted.Status(400, "invalid_kind") else null }

            harness.repository.refreshNow()
            harness.pass(LONG_WAIT / 20)

            assertEquals(setOf(5L, 7L), harness.backend.liveEntries().keys)
            assertNull(harness.entry(6), "the dropped one was taken back")
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun row2AndRow4ASingleRefusedChangeIsIsolatedWithItsOwnBackoff() {
        listOf(Scripted.Status(400, "invalid_request"), Scripted.Status(413, "payload_too_large")).forEach { refusal ->
            harnessTest { harness ->
                harness.withThreeChanges()
                harness.backend.refuseBatch = { batch -> if (batch.hasGame(6)) refusal else null }

                harness.repository.refreshNow()
                harness.pass(LONG_WAIT / 20)

                assertEquals(setOf(5L, 7L), harness.backend.liveEntries().keys)
                val kept = assertNotNull(harness.pendingEntry(6))
                assertTrue(kept.attempts >= 1)
                assertNull(kept.sentRevision)
                assertEquals(1, harness.pendingRows().size)
            }
        }
    }

    @Test
    fun row6ARefusedSessionWipesWithTheChangesCountedAsLost() =
        harnessTest { harness ->
            harness.withThreeChanges()
            harness.backend.refuseBatch = { Scripted.Status(401) }

            assertEquals(SyncResult.SignedOut, harness.repository.refreshNow())
            harness.settle()

            assertEquals(1, harness.sessionsEnded)
            assertEquals(3, harness.repository.lost.value.count)
        }

    private fun List<SyncChange>.hasGame(id: Long) = any { it.igdbGameId == id }

    private fun outage(
        row: String,
        refusal: Scripted,
        failure: LibraryFailure,
    ) = harnessTest { harness ->
        harness.withThreeChanges()
        harness.backend.refuseBatch = { refusal }
        val before = harness.backend.count("GET changes")

        assertEquals(SyncResult.Failed(failure), harness.repository.refreshNow(), row)

        harness.assertAllKept(row, marked = true)
        assertEquals(before, harness.backend.count("GET changes"), "$row: an outage does not pull")
        assertTrue(
            harness.repository.status.value is SyncStatus.Failed ||
                harness.repository.status.value is SyncStatus.Offline,
        )
    }
}
