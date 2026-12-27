// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PushBatchTest {
    @Test
    fun aBatchHoldsAtMostOneHundredChangesAndAListIsMadeBeforeItsGames() =
        storeTest { store, database, _ ->
            (1L..150L).forEach { store.setStatus(it, "playing", null) }
            store.createList("a", "Mine", null)
            store.setOnList("a", 1, true)

            val batch = store.nextBatch(100) { _, _ -> true }

            assertEquals(100, batch.size)
            assertEquals(batch.map { it.seq }.sorted(), batch.map { it.seq }, "oldest first")
            assertEquals(100, database.queue().due(Long.MAX_VALUE, 1_000).count { it.sentRevision != null })
            // The server answered, so those changes are done.
            batch.forEach { database.pending().delete(it.kind, it.entityKey) }
            val rest = store.nextBatch(100) { _, _ -> true }
            val everything = batch + rest
            val create = everything.indexOfFirst { it.kind == KIND_LIST }
            val tick = everything.indexOfFirst { it.kind == KIND_LIST_ITEM }
            assertTrue(create in 0 until tick, "the list's own change goes before the game on it")
        }

    @Test
    fun aGameOnAListIsHeldBackWhileTheListIsNotOnTheServer() =
        storeTest { store, database, _ ->
            store.createList("a", "Mine", null)
            store.setOnList("a", 1, true)
            // The list's creation is put off, so a request carrying only the game would be refused.
            val create = checkNotNull(database.pending().get(KIND_LIST, "a"))
            database.pending().upsert(create.copy(nextAttemptAt = Long.MAX_VALUE))

            val batch = store.nextBatch(100) { _, _ -> true }

            assertEquals(emptyList(), batch)
        }

    @Test
    fun theBodyStaysUnderTheLimitEvenWhenEachChangeIsLarge() =
        harnessTest { harness ->
            harness.signInAndSync()
            val notes = "x".repeat(8_000)
            (1L..100L).forEach { harness.repository.readGame(it) }
            harness.goOffline()
            (1L..100L).forEach { id ->
                harness.inspect { _, store, _ -> store.setStatus(id, "playing", """{"notes":"$notes"}""") }
            }
            harness.goOnline()
            harness.repository.refreshNow()
            harness.pass(LONG_WAIT / 4)

            assertTrue(harness.backend.bodySizes.size > 1, "one request could not carry them all")
            assertTrue(harness.backend.bodySizes.all { it <= 240 * 1024 }, "sizes: ${harness.backend.bodySizes}")
            assertTrue(harness.backend.received.size >= 100)
            assertEquals(100, harness.backend.liveEntries().size)
        }

    @Test
    fun noRequestCarriesMoreThanOneHundredChanges() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.inspect { _, store, _ -> (1L..250L).forEach { store.setStatus(it, "playing", null) } }
            harness.goOnline()
            harness.repository.refreshNow()
            harness.pass(LONG_WAIT / 4)

            assertEquals(250, harness.backend.liveEntries().size)
            assertEquals(3, harness.backend.count("POST sync"), "100, 100 and 50")
        }
}
