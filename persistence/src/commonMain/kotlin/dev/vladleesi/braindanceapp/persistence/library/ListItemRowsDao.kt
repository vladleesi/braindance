// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.Dao
import androidx.room3.Query

/**
 * Reads of list rows that the statements of [ListItemDao] change in bulk: what a page may show of them, read before
 * the statement runs, so that the dates they move can be reported.
 */
@Dao
internal interface ListItemRowsDao {
    /** Every game of a list, live or hidden. */
    @Query("SELECT * FROM list_items WHERE list_id = :listId")
    suspend fun forList(listId: String): List<ListItemRow>

    /** What [ListItemDao.sweep] deletes among the items a page shows: read before the sweep. */
    @Query(
        "SELECT * FROM list_items WHERE present = 1 AND seen_generation < :generation AND " +
            "(list_id || '/' || game_id) NOT IN (SELECT entity_key FROM pending_changes WHERE kind = 'list_item')",
    )
    suspend fun visibleUnseen(generation: Long): List<ListItemRow>

    /** What [ListItemDao.deleteOrphans] deletes among the items a page shows: read before it. */
    @Query("SELECT * FROM list_items WHERE present = 1 AND list_id NOT IN (SELECT id FROM lists)")
    suspend fun visibleOrphans(): List<ListItemRow>
}
