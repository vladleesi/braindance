// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert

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
