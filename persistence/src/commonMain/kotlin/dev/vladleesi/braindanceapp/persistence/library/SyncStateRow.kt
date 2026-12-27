// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey

/** The single row (`id` is always 1) that says whose library this file holds and how far it has been synced. */
@Entity(tableName = "sync_state")
internal data class SyncStateRow(
    @PrimaryKey val id: Int = SYNC_STATE_ID,
    @ColumnInfo(name = "owner_user_id") val ownerUserId: String,
    val cursor: String?,
    /** Grows with every full resync. Rows not seen in the current one are swept when it ends. */
    val generation: Long,
    val resyncing: Boolean,
    @ColumnInfo(name = "first_sync_done") val firstSyncDone: Boolean,
    @ColumnInfo(name = "last_pull_at") val lastPullAt: Long?,
    @ColumnInfo(name = "last_full_sync_at") val lastFullSyncAt: Long?,
    @ColumnInfo(name = "caps_at") val capsAt: Long?,
    @ColumnInfo(name = "caps_etag") val capsEtag: String?,
    @ColumnInfo(name = "caps_games") val capsGames: Int?,
    @ColumnInfo(name = "caps_lists") val capsLists: Int?,
    @ColumnInfo(name = "caps_games_per_list") val capsGamesPerList: Int?,
    @ColumnInfo(name = "caps_list_games_total") val capsListGamesTotal: Int?,
    @ColumnInfo(name = "next_seq") val nextSeq: Long,
    val failures: Int,
    /** Do not start an automatic run before this time, when the server asked to wait. */
    @ColumnInfo(name = "retry_at") val retryAt: Long?,
    @ColumnInfo(name = "drift_resync_at") val driftResyncAt: Long?,
) {
    companion object {
        const val SYNC_STATE_ID = 1
    }
}
