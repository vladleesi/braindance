// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.Dao
import androidx.room3.Query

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
