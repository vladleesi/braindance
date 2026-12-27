// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert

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
