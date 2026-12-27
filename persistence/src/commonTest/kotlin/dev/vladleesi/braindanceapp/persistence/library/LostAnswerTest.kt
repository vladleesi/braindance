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
 * An answer that never arrives after the server applied the change. The device must go on to remember that it sent it,
 * so that what the player does next, taking the change back, is sent too and not dropped as a no-op against a shadow
 * that is older than the server's state (T3 rows 13 to 15, decision S1).
 */
class LostAnswerTest {
    private enum class Cut { Lost, Garbage, GatewayTimeout, TimeBound }

    private fun Harness.cutFirstPost(cut: Cut) {
        when (cut) {
            Cut.Lost -> scriptFrom("POST sync", 1, Scripted.LostAfterApply)
            Cut.Garbage -> scriptFrom("POST sync", 1, Scripted.GarbageAfterApply)
            Cut.GatewayTimeout -> scriptFrom("POST sync", 1, Scripted.GatewayAfterApply(504))
            // The answer is held until the run's time bound cancels the request.
            Cut.TimeBound -> holdAfterApply("POST sync", 1)
        }
    }

    private suspend fun entryReversalIsSent(
        harness: Harness,
        cut: Cut,
    ) {
        harness.signInAndSync()
        harness.repository.readGame(5)
        harness.cutFirstPost(cut)
        harness.repository.setStatus(5, LibraryStatus.Playing)
        harness.passUntilRuns(2)
        assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries(), "$cut: the server applied it")
        val marked = assertNotNull(harness.pendingEntry(5), "$cut: still pending")
        assertEquals(marked.revision, marked.sentRevision, "$cut: and remembered as sent")

        // The player takes it back: the shadow says the game is absent, so a naive no-op check would drop this.
        harness.repository.removeFromCollection(5)
        harness.settle()
        assertEquals(2, assertNotNull(harness.pendingEntry(5), "$cut: the reversal is kept").revision)

        harness.goOnline()
        harness.backend.gateAfterApply = { _, _ -> }
        harness.pass(LONG_WAIT / 10)
        assertEquals(
            true,
            harness.backend.received
                .last()
                .removed,
            "$cut: the removal was sent",
        )
        assertTrue(5L !in harness.backend.liveEntries(), "$cut: the server ends without the game")
        assertNull(harness.entry(5))
        assertEquals(0, harness.pendingRows().size)
        harness.repository.refreshNow()
        harness.settle()
        assertNull(harness.entry(5), "$cut: a later pull changes nothing")
    }

    @Test
    fun aReversalAfterALostAnswerIsSentNotDropped() = harnessTest { harness -> entryReversalIsSent(harness, Cut.Lost) }

    @Test
    fun aReversalAfterAnAnswerThatDoesNotParseIsSentNotDropped() =
        harnessTest { harness -> entryReversalIsSent(harness, Cut.Garbage) }

    @Test
    fun aReversalAfterAGatewayTimeoutIsSentNotDropped() =
        harnessTest { harness -> entryReversalIsSent(harness, Cut.GatewayTimeout) }

    @Test
    fun aReversalAfterTheRunWasCutShortIsSentNotDropped() =
        harnessTest(limits = RunLimits(wallTime = 5.seconds)) { harness -> entryReversalIsSent(harness, Cut.TimeBound) }

    @Test
    fun aGameTakenOffAListAfterALostAddIsSentToo() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "L")
            harness.signInAndSync()
            harness.repository.readGame(7)
            harness.scriptFrom("POST sync", 1, Scripted.LostAfterApply)
            harness.repository.setOnList(LIST_A, 7, true)
            harness.passUntilRuns(2)
            assertEquals(setOf(7L), harness.backend.listItems(LIST_A), "the server took the add")

            harness.repository.setOnList(LIST_A, 7, false)
            harness.settle()
            assertNotNull(harness.pendingFor(KIND_LIST_ITEM, "$LIST_A/7"), "the removal is not dropped")

            harness.goOnline()
            harness.pass(LONG_WAIT / 10)
            assertEquals(emptySet(), harness.backend.listItems(LIST_A))
            assertNull(harness.item(LIST_A, 7))
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aListRenamedBackAfterALostRenameIsSentToo() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "A")
            harness.signInAndSync()
            harness.scriptFrom("POST sync", 1, Scripted.LostAfterApply)
            harness.repository.editList(LIST_A, "B", null)
            harness.passUntilRuns(2)
            assertEquals("B", harness.backend.listName(LIST_A))

            harness.repository.editList(LIST_A, "A", null)
            harness.settle()
            assertNotNull(harness.pendingFor(KIND_LIST, LIST_A), "renaming back is not dropped")

            harness.goOnline()
            harness.pass(LONG_WAIT / 10)
            assertEquals("A", harness.backend.listName(LIST_A))
            assertEquals("A", harness.list(LIST_A)?.name)
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun theMarksOfAPartialBatchStayUntilTheirAnswerArrives() =
        storeTest { store, db, _ ->
            store.setStatus(1, "playing", null)
            store.setStatus(2, "playing", null)
            store.nextBatch(2) { _, _ -> true }

            assertEquals(listOf("1"), store.nextBatch(1) { _, _ -> true }.map { it.entityKey })
            assertEquals(1, db.pending().get(KIND_ENTRY, "2")?.sentRevision, "the unsent one keeps its mark")

            store.removeEntry(2)
            assertEquals(2, db.pending().get(KIND_ENTRY, "2")?.revision, "kept although the shadow is absent")
        }

    @Test
    fun aMarkSurvivesTheAppBeingClosedAndOpenedAgain() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.scriptFrom("POST sync", 1, Scripted.LostAfterApply)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.passUntilRuns(2)
            val before = assertNotNull(harness.pendingEntry(5))
            assertEquals(before.revision, before.sentRevision)

            // The app is closed and opened again with the same account, so there is no new sign-in.
            harness.stop()
            harness.goOffline()
            harness.start()
            // In the background no run starts, so what adoption did to the marks can be seen before a run marks again.
            harness.repository.background()
            harness.settle()

            val after = assertNotNull(harness.pendingEntry(5))
            assertEquals(after.revision, after.sentRevision, "opening the database or adopting the account keeps it")
        }
}
