// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.Dao
import androidx.room3.Query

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
