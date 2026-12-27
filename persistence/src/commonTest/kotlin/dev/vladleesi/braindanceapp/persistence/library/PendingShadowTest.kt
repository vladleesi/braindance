// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.ListItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** A pulled change never overwrites what the player changed and has not sent: it only updates what the server holds. */
class PendingShadowTest {
    @Test
    fun aPulledEntryOnlyUpdatesTheShadowWhileAChangeWaits() =
        storeTest { store, database, _ ->
            store.setStatus(5, "playing", null)

            store.applyPage(changesOf(entries = listOf(entryOf(5, "completed", version = 4))))

            val row = checkNotNull(database.entries().get(5))
            assertEquals("playing", row.status)
            assertEquals("completed", row.serverStatus)
            assertEquals(4, row.serverVersion)
            assertNotNull(database.pending().get(KIND_ENTRY, "5"))
        }

    @Test
    fun aPulledEntryWithNothingWaitingReplacesWhatThePlayerSees() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(entries = listOf(entryOf(5, "completed", notes = "great"))))

            val row = checkNotNull(database.entries().get(5))
            assertEquals("completed", row.status)
            assertEquals("completed", row.serverStatus)
            assertEquals("""{"notes":"great"}""", row.fields)
            assertEquals(SHELF_COLLECTION, row.shelf)
        }

    @Test
    fun aPulledRemovalOnlyUpdatesTheShadowWhileAChangeWaits() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(entries = listOf(entryOf(5, "playing"))))
            store.setStatus(5, "completed", null)

            store.applyPage(changesOf(entries = listOf(entryOf(5, null, removed = true, version = 3)), cursor = "2"))

            val row = checkNotNull(database.entries().get(5))
            assertEquals("completed", row.status)
            assertNull(row.serverStatus)
        }

    @Test
    fun aPulledRemovalDeletesTheEntryWhenNothingWaits() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(entries = listOf(entryOf(5, "playing"))))

            store.applyPage(changesOf(entries = listOf(entryOf(5, null, removed = true, version = 2)), cursor = "2"))

            assertNull(database.entries().get(5))
        }

    @Test
    fun aPulledListChangeKeepsAnEditThatWaits() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(lists = listOf(serverList("a", "First"))))
            store.editList("a", "Mine", null)

            store.applyPage(changesOf(lists = listOf(serverList("a", "Theirs")), cursor = "2"))

            val row = checkNotNull(database.lists().get("a"))
            assertEquals("Mine", row.name)
            assertEquals("Theirs", row.serverName)
        }

    @Test
    fun aPulledGameOnAListKeepsATickThatWaits() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(lists = listOf(serverList("a", "First"))))
            store.setOnList("a", 5, true)

            store.applyPage(
                changesOf(items = listOf(ListItem("a", 5, "2026-12-01T10:00:00Z", removed = true)), cursor = "2"),
            )

            val row = checkNotNull(database.listItems().get("a", 5))
            assertEquals(true, row.present)
            assertEquals(false, row.serverPresent)
        }
}
