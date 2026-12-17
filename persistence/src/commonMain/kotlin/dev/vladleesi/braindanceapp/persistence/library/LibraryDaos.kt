// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert

internal data class StatusCount(
    val status: String?,
    val count: Int,
)

@Dao
internal interface EntryDao {
    @Query("SELECT * FROM entries WHERE game_id = :gameId")
    suspend fun get(gameId: Long): EntryRow?

    @Upsert
    suspend fun upsert(row: EntryRow)

    @Query("DELETE FROM entries WHERE game_id = :gameId")
    suspend fun delete(gameId: Long)

    @Query("SELECT COUNT(*) FROM entries WHERE shelf > 0")
    suspend fun countOnShelves(): Int

    @Query("SELECT status AS status, COUNT(*) AS count FROM entries WHERE shelf = 1 GROUP BY status")
    suspend fun collectionCounts(): List<StatusCount>

    @Query("SELECT COUNT(*) FROM entries WHERE shelf = 2")
    suspend fun wishlistCount(): Int

    /** Entries not seen by the full resync [generation] and with no change waiting to be sent. */
    @Query(
        "DELETE FROM entries WHERE seen_generation < :generation AND game_id NOT IN " +
            "(SELECT game_id FROM pending_changes WHERE kind = 'entry' AND game_id IS NOT NULL)",
    )
    suspend fun sweep(generation: Long)
}

@Dao
internal interface GameDao {
    @Query("SELECT * FROM games WHERE game_id = :gameId")
    suspend fun get(gameId: Long): GameRow?

    @Upsert
    suspend fun upsert(row: GameRow)

    /** Games nothing refers to any more: no entry and no list item names them. */
    @Query(
        "DELETE FROM games WHERE (from_server = 0 OR seen_generation < :generation) " +
            "AND game_id NOT IN (SELECT game_id FROM entries) AND game_id NOT IN (SELECT game_id FROM list_items)",
    )
    suspend fun sweep(generation: Long)
}

@Dao
internal interface ListDao {
    @Query("SELECT * FROM lists WHERE id = :id")
    suspend fun get(id: String): ListRow?

    @Upsert
    suspend fun upsert(row: ListRow)

    @Query("DELETE FROM lists WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM lists WHERE present = 1")
    suspend fun countPresent(): Int

    @Query(
        "DELETE FROM lists WHERE seen_generation < :generation AND id NOT IN " +
            "(SELECT entity_key FROM pending_changes WHERE kind = 'list')",
    )
    suspend fun sweep(generation: Long)
}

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

    /** Takes back a hidden list's items to what the server holds. */
    @Query("UPDATE list_items SET present = server_present WHERE list_id = :listId")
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

/** Counts and lookups over a list's games, kept apart from their changes. */
@Dao
internal interface ListItemCountDao {
    @Query("SELECT COUNT(*) FROM list_items WHERE list_id = :listId AND present = 1")
    suspend fun countInList(listId: String): Int

    @Query(
        "SELECT COUNT(*) FROM list_items li JOIN lists l ON l.id = li.list_id " +
            "WHERE li.present = 1 AND l.present = 1",
    )
    suspend fun countInAllLists(): Int

    @Query(
        "SELECT li.list_id FROM list_items li JOIN lists l ON l.id = li.list_id " +
            "WHERE li.game_id = :gameId AND li.present = 1 AND l.present = 1",
    )
    suspend fun listIdsOf(gameId: Long): List<String>
}

@Dao
internal interface PendingDao {
    @Query("SELECT * FROM pending_changes WHERE kind = :kind AND entity_key = :key")
    suspend fun get(
        kind: String,
        key: String,
    ): PendingRow?

    @Upsert
    suspend fun upsert(row: PendingRow)

    @Query("DELETE FROM pending_changes WHERE kind = :kind AND entity_key = :key")
    suspend fun delete(
        kind: String,
        key: String,
    )

    @Query("DELETE FROM pending_changes WHERE (kind = 'list' AND entity_key = :listId) OR list_id = :listId")
    suspend fun deleteForList(listId: String)

    @Query("DELETE FROM pending_changes WHERE kind = 'list_item' AND list_id = :listId")
    suspend fun deleteItemsOfList(listId: String)

    @Query("SELECT COUNT(*) FROM pending_changes")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM pending_changes WHERE kind = 'list_item' AND list_id = :listId")
    suspend fun countItemsOfList(listId: String): Int
}

/** The queue of changes waiting to be sent: which are due, what is in flight, and when the rest is. */
@Dao
internal interface PendingQueueDao {
    /** The changes whose time has come, in the order they were first made. */
    @Query("SELECT * FROM pending_changes WHERE next_attempt_at <= :now ORDER BY seq ASC LIMIT :limit")
    suspend fun due(
        now: Long,
        limit: Int,
    ): List<PendingRow>

    /** The earliest time a change that is not due yet becomes due. */
    @Query("SELECT MIN(next_attempt_at) FROM pending_changes")
    suspend fun earliestAttempt(): Long?

    @Query("UPDATE pending_changes SET sent_revision = revision WHERE kind = :kind AND entity_key = :key")
    suspend fun markSent(
        kind: String,
        key: String,
    )

    @Query("UPDATE pending_changes SET next_attempt_at = :at WHERE next_attempt_at > :at")
    suspend fun makeDueBy(at: Long)
}

@Dao
internal interface SyncStateDao {
    @Query("SELECT * FROM sync_state WHERE id = 1")
    suspend fun get(): SyncStateRow?

    @Upsert
    suspend fun upsert(row: SyncStateRow)
}
