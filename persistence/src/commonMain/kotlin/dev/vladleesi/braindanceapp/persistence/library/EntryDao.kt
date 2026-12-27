// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert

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

    /** What [sweep] deletes among the entries on a shelf, which a page may show: read before the sweep. */
    @Query(
        "SELECT * FROM entries WHERE shelf > 0 AND seen_generation < :generation AND game_id NOT IN " +
            "(SELECT game_id FROM pending_changes WHERE kind = 'entry' AND game_id IS NOT NULL)",
    )
    suspend fun visibleUnseen(generation: Long): List<EntryRow>
}
