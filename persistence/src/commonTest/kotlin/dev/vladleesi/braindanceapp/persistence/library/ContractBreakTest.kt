// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * An answer that says too little about a change, where the real server always says enough: no state with `applied`,
 * no result for the change, or an outcome this app does not know. Nothing is learned from it, so the change stays
 * waiting with its mark and its own backoff and is sent again, never reverted or deleted (decision S3). `ignored`
 * without state is not one of them: the server gives it for a removal of what it has no row for, and for a change that
 * said `known` and that a deletion it no longer keeps beats (see `IgnoredWithoutStateTest`).
 */
class ContractBreakTest {
    private enum class Cell(
        val label: String,
    ) {
        EntrySet("ES A0"),
        EntryRemove("ER A0"),
        ListCreate("LC A0"),
        ItemAdd("IA A0"),
        ItemRemove("IR A0"),
        MissingResult("missing result"),
        UnknownOutcome("unknown outcome"),
        NotApplied("helper does not apply"),
    }

    private suspend fun Harness.prepare(cell: Cell): String {
        when (cell) {
            Cell.EntryRemove -> backend.serverSetStatus(5, "playing")
            Cell.ItemAdd -> backend.serverCreateList(LIST_A, "L")
            Cell.ItemRemove -> {
                backend.serverCreateList(LIST_A, "L")
                backend.serverAddToList(LIST_A, 5)
            }
            else -> Unit
        }
        signInAndSync()
        repository.readGame(5)
        backend.breakage = { Breakage(kind(cell), apply = cell != Cell.NotApplied) }
        val key =
            when (cell) {
                Cell.EntrySet, Cell.MissingResult, Cell.UnknownOutcome, Cell.NotApplied -> {
                    repository.setStatus(5, LibraryStatus.Playing)
                    "5"
                }
                Cell.EntryRemove -> {
                    repository.removeFromCollection(5)
                    "5"
                }
                Cell.ListCreate -> repository.createList("New", null)
                Cell.ItemAdd -> {
                    repository.setOnList(LIST_A, 5, true)
                    "$LIST_A/5"
                }
                Cell.ItemRemove -> {
                    repository.setOnList(LIST_A, 5, false)
                    "$LIST_A/5"
                }
            }
        settle()
        return key
    }

    private fun kind(cell: Cell): Breakage.Kind =
        when (cell) {
            Cell.MissingResult -> Breakage.Kind.MissingResult
            Cell.UnknownOutcome -> Breakage.Kind.UnknownOutcome
            else -> Breakage.Kind.AppliedWithoutState
        }

    private fun pendingKind(cell: Cell): String =
        when (cell) {
            Cell.ListCreate -> KIND_LIST
            Cell.ItemAdd, Cell.ItemRemove -> KIND_LIST_ITEM
            else -> KIND_ENTRY
        }

    private fun cellTest(cell: Cell) =
        harnessTest { harness ->
            val key = harness.prepare(cell)
            val kind = pendingKind(cell)
            val before = harness.pendingFor(kind, key)
            assertNotNull(before, "${cell.label}: a change is waiting")
            harness.passUntilRuns(2)

            val sentAt = harness.backend.requestTimes.last()
            assertEquals(1, harness.backend.count("POST sync"), "${cell.label}: one request")
            val kept = assertNotNull(harness.pendingFor(kind, key), "${cell.label}: the change is kept, not dropped")
            assertEquals(kept.revision, kept.sentRevision, "${cell.label}: and still marked as sent")
            assertEquals(1, kept.attempts, "${cell.label}: one attempt")
            assertTrue(kept.nextAttemptAt in (sentAt + 4_000)..(sentAt + 6_000), "${cell.label}: its own backoff")
            val report = harness.reports.last().second
            assertEquals(1, report.unmatched, "${cell.label}: counted as an answer that said too little")
            assertNull(harness.failure(), "${cell.label}: no notice")
            if (kind == KIND_ENTRY && cell != Cell.EntryRemove) {
                assertEquals("playing", harness.entry(5)?.status, "${cell.label}: what the player sees stays")
                // The pull of the same run brings a state the server did apply. A change it never applied leaves none.
                if (cell == Cell.NotApplied) assertNull(harness.entry(5)?.serverStatus, "${cell.label}: shadow")
            }

            // The next request goes out only after the backoff, and an honest answer then settles it.
            harness.pass(1.seconds)
            assertEquals(1, harness.backend.count("POST sync"), "${cell.label}: not before the backoff ends")
            harness.backend.breakage = { null }
            harness.pass(LONG_WAIT / 20)
            assertEquals(2, harness.backend.count("POST sync"), "${cell.label}: sent again once")
            assertNull(harness.pendingFor(kind, key), "${cell.label}: and adopted")
        }

    @Test
    fun anAppliedEntrySetWithoutTheEntryIsRetriedWithItsMark() = cellTest(Cell.EntrySet)

    @Test
    fun anAppliedEntryRemovalWithoutTheEntryIsRetriedWithItsMark() = cellTest(Cell.EntryRemove)

    @Test
    fun anAppliedListCreateWithoutTheListIsRetriedWithItsMark() = cellTest(Cell.ListCreate)

    @Test
    fun anAppliedItemAddWithoutTheItemIsRetriedWithItsMark() = cellTest(Cell.ItemAdd)

    @Test
    fun anAppliedItemRemovalWithoutTheItemIsRetriedWithItsMark() = cellTest(Cell.ItemRemove)

    @Test
    fun aChangeWithoutAResultIsRetriedWithItsMark() = cellTest(Cell.MissingResult)

    @Test
    fun anOutcomeThisAppDoesNotKnowIsRetriedWithItsMark() = cellTest(Cell.UnknownOutcome)

    @Test
    fun anAnswerThatIsMissingForAChangeTheServerNeverAppliedIsRetriedToo() = cellTest(Cell.NotApplied)

    @Test
    fun aReversalAfterAnUnknownOutcomeThatTheServerAppliedIsSentNotDropped() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.backend.breakage = { Breakage(Breakage.Kind.UnknownOutcome, apply = true) }
            // The pull that would show the server's state fails, so only the mark can tell the change was sent.
            harness.backend.script = { route, _ -> if (route == "GET changes") Scripted.Unreachable else null }
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.passUntilRuns(2)
            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries(), "the server applied it")

            // The player takes it back before the backoff ends.
            harness.repository.removeFromCollection(5)
            harness.settle()
            harness.backend.breakage = { null }
            harness.goOnline()
            harness.pass(LONG_WAIT / 20)

            assertEquals(emptyMap(), harness.backend.liveEntries(), "the removal was sent after the backoff")
            assertNull(harness.entry(5))
            assertEquals(0, harness.pendingRows().size)
        }
}
