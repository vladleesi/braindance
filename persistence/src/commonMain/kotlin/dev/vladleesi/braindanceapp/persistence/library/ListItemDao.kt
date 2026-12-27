// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert

@Dao
internal interface ListItemDao {
    @Query("SELECT * FROM list_items WHERE list_id = :listId AND game_id = :gameId")
    suspend fun get(
        listId: String,
        gameId: Long,
    ): ListItemRow?

    @Upsert
    suspend fun upsert(row: ListItemRow)

    @Query("DELETE FROM list_items WHERE list_id = :listId AND game_id = :gameId")
    suspend fun delete(
        listId: String,
        gameId: Long,
    )

    @Query("DELETE FROM list_items WHERE list_id = :listId")
    suspend fun deleteForList(listId: String)

    /** How many lists the game is on, live or hidden. */
    @Query("SELECT COUNT(*) FROM list_items WHERE game_id = :gameId")
    suspend fun countForGame(gameId: Long): Int

    @Query("UPDATE list_items SET present = 0 WHERE list_id = :listId")
    suspend fun hideForList(listId: String)

    /**
     * Takes back a hidden list's items to what the server holds, date included: an item put back after a removal that
     * was sent carries a local date, and the server's is the one it holds.
     */
    @Query(
        "UPDATE list_items SET present = server_present, added_at = COALESCE(server_added_at, added_at) " +
            "WHERE list_id = :listId",
    )
    suspend fun restoreForList(listId: String)

    @Query(
        "DELETE FROM list_items WHERE seen_generation < :generation AND (list_id || '/' || game_id) NOT IN " +
            "(SELECT entity_key FROM pending_changes WHERE kind = 'list_item')",
    )
    suspend fun sweep(generation: Long)

    /** Items whose list is gone. They arrive before their list when the list was renamed after they were added. */
    @Query("DELETE FROM list_items WHERE list_id NOT IN (SELECT id FROM lists)")
    suspend fun deleteOrphans()
}
