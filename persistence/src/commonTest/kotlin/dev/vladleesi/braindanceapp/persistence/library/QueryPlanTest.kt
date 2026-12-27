// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.useReaderConnection
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ListRequest
import dev.vladleesi.braindanceapp.data.library.ShelfRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** At a library of the account's caps, each paged query names its index and never scans a whole table. */
class QueryPlanTest {
    private fun assertIndexed(
        plan: List<String>,
        index: String,
    ) {
        assertTrue(plan.any { "USING INDEX $index" in it || "USING COVERING INDEX $index" in it }, "no $index in $plan")
        assertFalse(plan.any { it.startsWith("SCAN e") || it.startsWith("SCAN li") }, "a table is scanned: $plan")
        assertFalse(plan.any { "TEMP B-TREE" in it }, "the order needs a sort: $plan")
    }

    @Test
    fun theShelvesAndListPagesUseTheirIndexAtTheCaps() =
        harnessTest { harness ->
            harness.seedAtCaps()
            harness.signInAndSync()
            assertEquals(true, harness.syncState().firstSyncDone)
            val firstPage = harness.repository.page(status = LibraryStatus.Playing).value()
            assertTrue(firstPage.nextCursor != null)
            val listId = "00000000-0000-4000-8000-000000000007"
            val firstListPage =
                harness.repository
                    .listGames(
                        ListRequest(listId, LibrarySort.Added, null, null),
                    ).value()
                    .page

            harness.inspect { database, _, reads ->
                suspend fun plan(query: SqlQuery) = reads.explain(query)
                // The first page and a later one, which adds the keyset condition.
                for (cursor in listOf(null, firstPage.nextCursor)) {
                    assertIndexed(
                        plan(
                            SqlBuilder.shelf(
                                ShelfRequest(false, LibraryStatus.Playing, LibrarySort.Added, null, cursor),
                                48,
                            ),
                        ),
                        "index_entries_status_added_at_game_id",
                    )
                    assertIndexed(
                        plan(SqlBuilder.shelf(ShelfRequest(false, null, LibrarySort.Added, null, cursor), 48)),
                        "index_entries_shelf_added_at_game_id",
                    )
                    assertIndexed(
                        plan(SqlBuilder.shelf(ShelfRequest(true, null, LibrarySort.Added, null, cursor), 48)),
                        "index_entries_shelf_added_at_game_id",
                    )
                }
                for (cursor in listOf(null, firstListPage.nextCursor)) {
                    assertIndexed(
                        plan(SqlBuilder.list(ListRequest(listId, LibrarySort.Added, null, cursor), 48)),
                        "index_list_items_list_id_present_added_at_game_id",
                    )
                }
                val record = reads.explainRecord()
                assertTrue(record.any { "SEARCH entries USING INTEGER PRIMARY KEY" in it }, "$record")
                assertTrue(record.any { "index_list_items_game_id" in it }, "$record")
                assertFalse(record.any { it.startsWith("SCAN list_items") || it.startsWith("SCAN entries") }, "$record")
                val bytes =
                    database.useReaderConnection { connection ->
                        val pages =
                            connection.usePrepared("PRAGMA page_count") {
                                it.step()
                                it.getLong(0)
                            }
                        val size =
                            connection.usePrepared("PRAGMA page_size") {
                                it.step()
                                it.getLong(0)
                            }
                        pages * size
                    }
                println("PERSISTENCE-SIZE database at the caps: $bytes bytes")
            }
        }
}
