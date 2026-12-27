// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert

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
