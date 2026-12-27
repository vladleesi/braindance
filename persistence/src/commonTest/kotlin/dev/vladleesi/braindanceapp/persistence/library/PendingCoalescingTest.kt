// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.persistence.parseObject
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class PendingCoalescingTest {
    @Test
    fun theLatestStatusWinsAndTheFirstSequenceIsKept() =
        storeTest { store, database, _ ->
            store.setStatus(1, "playing", null)
            val first = checkNotNull(database.pending().get(KIND_ENTRY, "1"))
            advanceTimeBy(5.seconds)

            store.setStatus(1, "completed", null)

            val merged = checkNotNull(database.pending().get(KIND_ENTRY, "1"))
            assertEquals("""{"status":"completed"}""", merged.fields)
            assertEquals(first.seq, merged.seq)
            assertEquals(2, merged.revision)
            assertEquals(first.modifiedAt + 5_000, merged.modifiedAt)
            assertEquals(1, database.pending().count())
        }

    @Test
    fun otherFieldsAreKeptWhenALaterChangeSetsOnlyTheStatus() =
        storeTest { store, database, _ ->
            store.setStatus(1, "playing", """{"notes":"loved it"}""")

            store.setStatus(1, "completed", null)

            val merged = checkNotNull(database.pending().get(KIND_ENTRY, "1"))
            assertEquals(JsonPrimitive("completed"), parseObject(merged.fields)["status"])
            assertEquals(JsonPrimitive("loved it"), parseObject(merged.fields)["notes"])
        }

    @Test
    fun addingThenRemovingAGameTheServerNeverHadLeavesNothing() =
        storeTest { store, database, _ ->
            store.setStatus(1, "playing", null)

            store.removeEntry(1)

            assertNull(database.pending().get(KIND_ENTRY, "1"))
            assertNull(database.entries().get(1))
        }

    @Test
    fun removingAGameTheServerHoldsKeepsARemoval() =
        storeTest { store, database, _ ->
            database.entries().upsert(onServer(1, "playing"))

            store.removeEntry(1)

            val change = checkNotNull(database.pending().get(KIND_ENTRY, "1"))
            assertEquals(true, change.removed)
            assertEquals("{}", change.fields)
            assertEquals(SHELF_ABSENT, database.entries().get(1)?.shelf)
        }

    @Test
    fun removingThenAddingAgainClearsTheRemovalAndKeepsTheFields() =
        storeTest { store, database, _ ->
            database.entries().upsert(onServer(1, "playing"))
            store.removeEntry(1)

            store.setStatus(1, "completed", """{"rating":"8"}""")

            val change = checkNotNull(database.pending().get(KIND_ENTRY, "1"))
            assertEquals(false, change.removed)
            assertEquals(JsonPrimitive("completed"), parseObject(change.fields)["status"])
            assertEquals(JsonPrimitive("8"), parseObject(change.fields)["rating"])
        }

    @Test
    fun aChangeBackToWhatTheServerHoldsIsDroppedUnlessARequestIsInFlight() =
        storeTest { store, database, _ ->
            database.entries().upsert(onServer(1, "playing"))
            store.setStatus(1, "completed", null)
            store.setStatus(1, "playing", null)
            assertNull(database.pending().get(KIND_ENTRY, "1"), "equal to the server's state: no change")

            store.setStatus(2, "playing", null)
            database.entries().upsert(checkNotNull(database.entries().get(2)).copy(serverStatus = "playing"))
            store.nextBatch(100) { _, _ -> true }
            store.setStatus(2, "playing", null)

            assertNotNull(database.pending().get(KIND_ENTRY, "2"), "a request in flight keeps its row")
        }

    @Test
    fun aListIsCreatedBeforeItsGamesAndRenamesMergeIntoTheCreate() =
        storeTest { store, database, _ ->
            store.createList("a", "First", null)
            store.setOnList("a", 5, true)
            store.editList("a", "Second", "About it")

            val create = checkNotNull(database.pending().get(KIND_LIST, "a"))
            val item = checkNotNull(database.pending().get(KIND_LIST_ITEM, "a/5"))
            assertEquals(JsonPrimitive("Second"), parseObject(create.fields)["name"])
            assertEquals(JsonPrimitive("About it"), parseObject(create.fields)["description"])
            assertEquals(true, create.seq < item.seq)
            assertEquals(2, database.pending().count())
        }

    @Test
    fun clearingADescriptionIsAChangeToNull() =
        storeTest { store, database, _ ->
            store.createList("a", "First", "About")
            store.editList("a", "First", null)

            val fields: JsonObject = parseObject(checkNotNull(database.pending().get(KIND_LIST, "a")).fields)
            assertEquals(JsonNull, fields["description"])
        }

    @Test
    fun deletingAListDropsTheChangesWaitingForItsGamesAndIsAlwaysSent() =
        storeTest { store, database, _ ->
            store.createList("a", "First", null)
            store.setOnList("a", 5, true)
            store.setOnList("a", 6, true)

            val deleted = store.deleteList("a")

            assertEquals("First", deleted?.name)
            assertEquals(0, database.pending().countItemsOfList("a"))
            val delete = checkNotNull(database.pending().get(KIND_LIST, "a"))
            assertEquals(true, delete.removed)
            assertEquals(false, database.lists().get("a")?.present)
        }

    @Test
    fun aGameAddedToAListAndTakenOffAgainLeavesNothing() =
        storeTest { store, database, _ ->
            store.createList("a", "First", null)
            database.lists().upsert(checkNotNull(database.lists().get("a")).copy(serverName = "First"))
            database.pending().delete(KIND_LIST, "a")

            store.setOnList("a", 5, true)
            store.setOnList("a", 5, false)

            assertNull(database.pending().get(KIND_LIST_ITEM, "a/5"))
            assertNull(database.listItems().get("a", 5))
        }

    private fun onServer(
        gameId: Long,
        status: String,
    ) = EntryRow(gameId, SHELF_COLLECTION, status, null, 1_000, status, null, 1_000, 1, 1)
}
