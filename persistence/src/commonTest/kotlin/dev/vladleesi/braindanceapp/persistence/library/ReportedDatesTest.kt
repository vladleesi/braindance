// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.ListGameKey
import dev.vladleesi.braindanceapp.data.library.ListItem
import dev.vladleesi.braindanceapp.data.library.SyncChangeResult
import dev.vladleesi.braindanceapp.data.library.SyncResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SERVER_DATE = "2026-12-01T10:00:00Z"
private const val OTHER_SERVER_DATE = "2026-12-02T10:00:00Z"
private val ServerDateMillis = 1_796_119_200_000L

/**
 * Which date keys a write reports as changed. A key is reported only when a page could have shown its date and it is
 * no longer the one the database holds: a crossing, a removal, a hide, a delete or a new date. A write that leaves the
 * shown date alone reports nothing, so the pages read before it keep theirs.
 */
class ReportedDatesTest {
    private fun LibraryStore.entryChanged(result: WriteResult): Set<Long> = (result as WriteResult.Done).changed.entries

    private fun WriteResult.items(): Set<ListGameKey> = (this as WriteResult.Done).changed.items

    private suspend fun LibraryStore.sendAll(results: List<SyncChangeResult>): Pushed =
        applyResults(nextBatch(100) { _, _ -> true }, SyncResponse(results))

    private fun entryResult(
        gameId: Long,
        status: String,
        addedAt: String,
        outcome: String = "applied",
        error: String? = null,
    ) = SyncChangeResult(
        kind = "entry",
        igdbGameId = gameId,
        outcome = outcome,
        error = error,
        entry = entryOf(gameId, status, addedAt = addedAt),
    )

    // Local changes

    @Test
    fun aLocalCrossingReportsTheEntryAndAChangeInsideTheShelfReportsNothing() =
        storeTest { store, _, _ ->
            store.applyPage(changesOf(entries = listOf(entryOf(1, "playing"), entryOf(2, "playing"))))

            assertEquals(setOf(1L), store.entryChanged(store.setStatus(1, "wishlist", null)))
            assertEquals(emptySet(), store.entryChanged(store.setStatus(2, "completed", null)))
        }

    @Test
    fun aLocalRemovalReportsTheEntryAndAnAddBackAfterItReportsNothing() =
        storeTest { store, _, _ ->
            store.applyPage(changesOf(entries = listOf(entryOf(1, "playing"))))

            assertEquals(setOf(1L), store.removeEntry(1).changed.entries)
            assertEquals(emptySet(), store.entryChanged(store.setStatus(1, "completed", null)), "no page showed it")
        }

    @Test
    fun takingAGameOffAListReportsItsItemAndPuttingItBackAfterAnUnsentRemovalReportsNothing() =
        storeTest { store, _, _ ->
            store.applyPage(
                changesOf(
                    lists = listOf(serverList("a", "First")),
                    items = listOf(ListItem("a", 5, SERVER_DATE, removed = false)),
                ),
            )

            assertEquals(setOf(ListGameKey("a", 5)), store.setOnList("a", 5, false).items())
            assertEquals(emptySet(), store.setOnList("a", 5, true).items(), "the row showed nothing in between")
        }

    @Test
    fun deletingAListReportsEveryItemItShowedAndNoneItHid() =
        storeTest { store, _, _ ->
            store.applyPage(
                changesOf(
                    lists = listOf(serverList("a", "First")),
                    items =
                        listOf(
                            ListItem("a", 5, SERVER_DATE, removed = false),
                            ListItem("a", 6, SERVER_DATE, removed = false),
                            ListItem("a", 7, SERVER_DATE, removed = false),
                        ),
                ),
            )
            store.setOnList("a", 7, false)

            val deleted = checkNotNull(store.deleteList("a"))

            assertEquals(setOf(ListGameKey("a", 5), ListGameKey("a", 6)), deleted.changed.items)
            assertEquals(emptySet(), deleted.changed.entries)
        }

    // Answers to a push

    @Test
    fun anAnswerThatKeepsTheDateReportsNothingAndOneThatDatesTheGameAgainReportsIt() =
        storeTest { store, _, _ ->
            store.applyPage(changesOf(entries = listOf(entryOf(1, "playing"), entryOf(2, "playing"))))
            store.setStatus(1, "completed", null)
            val same = store.sendAll(listOf(entryResult(1, "completed", SERVER_DATE)))
            assertTrue(same.changedDates.isEmpty, "the same date")

            store.setStatus(2, "wishlist", null)
            val dated = store.sendAll(listOf(entryResult(2, "wishlist", OTHER_SERVER_DATE)))
            assertEquals(setOf(2L), dated.changedDates.entries, "a new date")
        }

    @Test
    fun aRejectedCrossingRevertsTheEntryAndReportsIt() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(entries = listOf(entryOf(1, "playing"))))
            store.setStatus(1, "wishlist", null)

            val effects = store.sendAll(listOf(entryResult(1, "wishlist", SERVER_DATE, "rejected", "library_full")))

            assertEquals(setOf(1L), effects.changedDates.entries)
            val row = checkNotNull(database.entries().get(1))
            assertEquals(SHELF_COLLECTION, row.shelf)
            assertEquals(ServerDateMillis, row.addedAt)
        }

    @Test
    fun aListChangeThatIsRejectedPutsItsItemsBackAndReportsOnlyThoseWhoseDateOrPresenceChanged() =
        storeTest { store, database, _ ->
            store.applyPage(
                changesOf(
                    lists = listOf(serverList("a", "First")),
                    items =
                        listOf(
                            ListItem("a", 5, SERVER_DATE, removed = false),
                            ListItem("a", 6, SERVER_DATE, removed = false),
                        ),
                ),
            )
            store.editList("a", "Mine", null)
            val local = checkNotNull(database.listItems().get("a", 5))
            database.listItems().upsert(local.copy(addedAt = ServerDateMillis + 5_000))

            val rejected = SyncChangeResult(kind = "list", id = "a", outcome = "rejected", error = "invalid_name")
            val effects = store.sendAll(listOf(rejected))

            assertEquals(setOf(ListGameKey("a", 5)), effects.changedDates.items)
            assertEquals(ServerDateMillis, database.listItems().get("a", 5)?.addedAt, "the server's date is back")
        }

    // Pages of the feed

    @Test
    fun aPulledEntryWithTheSameDateReportsNothingAndWithANewDateReportsIt() =
        storeTest { store, _, _ ->
            val first = store.applyPage(changesOf(entries = listOf(entryOf(1, "playing", addedAt = SERVER_DATE))))
            assertTrue(first.changedDates.isEmpty, "nothing showed it before")

            val same =
                store.applyPage(
                    changesOf(
                        entries = listOf(entryOf(1, "completed", version = 2, addedAt = SERVER_DATE)),
                        cursor = "2",
                    ),
                )
            assertTrue(same.changedDates.isEmpty, "a change of status inside the shelf")

            val dated =
                store.applyPage(
                    changesOf(
                        entries = listOf(entryOf(1, "completed", version = 3, addedAt = OTHER_SERVER_DATE)),
                        cursor = "3",
                    ),
                )
            assertEquals(setOf(1L), dated.changedDates.entries)
        }

    @Test
    fun aPulledEntryWhileAChangeWaitsOnlyUpdatesTheShadowAndReportsNothing() =
        storeTest { store, _, _ ->
            store.applyPage(changesOf(entries = listOf(entryOf(1, "playing", addedAt = SERVER_DATE))))
            store.setStatus(1, "completed", null)

            val pulled =
                store.applyPage(
                    changesOf(
                        entries = listOf(entryOf(1, "completed", version = 2, addedAt = OTHER_SERVER_DATE)),
                        cursor = "2",
                    ),
                )

            assertTrue(pulled.changedDates.isEmpty)
        }

    @Test
    fun theSweepThatEndsAFullResyncReportsTheShownRowsItDeletesAndNotTheHiddenOnes() =
        storeTest { store, database, _ ->
            store.applyPage(
                changesOf(
                    entries = listOf(entryOf(1, "playing")),
                    lists = listOf(serverList("a", "First")),
                    items =
                        listOf(
                            ListItem("a", 5, SERVER_DATE, removed = false),
                            ListItem("a", 6, SERVER_DATE, removed = false),
                        ),
                ),
            )
            val generation = checkNotNull(store.syncState()).generation
            // A row off its shelf, a hidden item and an item of a list that is not there are what a sweep may meet.
            database.entries().upsert(EntryRow(2, SHELF_ABSENT, null, null, 1, null, null, null, null, generation))
            val shown = checkNotNull(database.listItems().get("a", 5))
            database.listItems().upsert(shown.copy(gameId = 8, present = false, seenGeneration = generation))
            database.listItems().upsert(shown.copy(listId = "ghost", gameId = 9, seenGeneration = generation + 1))
            store.startResync()

            val effects = store.applyPage(changesOf(cursor = "2"))

            assertEquals(setOf(1L), effects.changedDates.entries, "the entry on its shelf, not the one off it")
            assertEquals(
                setOf(ListGameKey("a", 5), ListGameKey("a", 6), ListGameKey("ghost", 9)),
                effects.changedDates.items,
                "every shown item the sweep deleted, and not the hidden one",
            )
        }
}
