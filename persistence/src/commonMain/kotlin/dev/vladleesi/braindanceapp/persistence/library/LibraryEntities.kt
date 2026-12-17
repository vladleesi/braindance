// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

// The library's tables (schema version 1). Times are epoch milliseconds, because the server's timestamps carry a
// varying number of fractional digits and cannot be sorted as text. There are no foreign keys: the feed can deliver a
// list's item before the list itself, and orphans are swept after a full resync.
//
// "Effective" columns hold what the player sees: the server's state with the local, unsent intent applied. The
// `server_*` columns hold the last state the server told this device about, so a rejected change can be taken back.

internal const val SHELF_ABSENT = 0
internal const val SHELF_COLLECTION = 1
internal const val SHELF_WISHLIST = 2

@Entity(
    tableName = "entries",
    indices = [
        Index(value = ["shelf", "added_at", "game_id"]),
        Index(value = ["status", "added_at", "game_id"]),
    ],
)
internal data class EntryRow(
    @PrimaryKey @ColumnInfo(name = "game_id") val gameId: Long,
    /** [SHELF_ABSENT], [SHELF_COLLECTION], or [SHELF_WISHLIST]. */
    val shelf: Int,
    /** The API name of the status, unknown names kept. Null when [shelf] is [SHELF_ABSENT]. */
    val status: String?,
    /** JSON of the optional fields (rating, hours, platform_id, started_on, finished_on, notes) that are set. */
    val fields: String?,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    /** Null when the server has no entry. */
    @ColumnInfo(name = "server_status") val serverStatus: String?,
    @ColumnInfo(name = "server_fields") val serverFields: String?,
    @ColumnInfo(name = "server_added_at") val serverAddedAt: Long?,
    @ColumnInfo(name = "server_version") val serverVersion: Long?,
    @ColumnInfo(name = "seen_generation") val seenGeneration: Long,
)

@Entity(tableName = "games")
internal data class GameRow(
    @PrimaryKey @ColumnInfo(name = "game_id") val gameId: Long,
    val name: String,
    /** The name in lower case, for sorting and searching. */
    @ColumnInfo(name = "name_key") val nameKey: String,
    /** The cover address as the server sent it, or null for an adult game. */
    @ColumnInfo(name = "cover_url") val coverUrl: String?,
    /** The start of the release period as `YYYY-MM-DD`. */
    @ColumnInfo(name = "release_date") val releaseDate: String?,
    @ColumnInfo(name = "release_precision") val releasePrecision: String?,
    /** The last day of the release period as `YYYY-MM-DD`: the key the server sorts by. */
    @ColumnInfo(name = "release_end") val releaseEnd: String?,
    val adult: Boolean,
    /** False for a game this device only heard about from a game page, until the feed delivers its facts. */
    @ColumnInfo(name = "from_server") val fromServer: Boolean,
    @ColumnInfo(name = "seen_generation") val seenGeneration: Long,
)

@Entity(tableName = "lists", indices = [Index(value = ["present", "created_at", "id"])])
internal data class ListRow(
    @PrimaryKey val id: String,
    /** False while a delete of the list is waiting to be sent. */
    val present: Boolean,
    val name: String?,
    val description: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    /** Null when the server does not have the list yet. */
    @ColumnInfo(name = "server_name") val serverName: String?,
    @ColumnInfo(name = "server_description") val serverDescription: String?,
    @ColumnInfo(name = "server_version") val serverVersion: Long?,
    @ColumnInfo(name = "seen_generation") val seenGeneration: Long,
)

@Entity(
    tableName = "list_items",
    primaryKeys = ["list_id", "game_id"],
    indices = [
        Index(value = ["list_id", "present", "added_at", "game_id"]),
        Index(value = ["game_id"]),
    ],
)
internal data class ListItemRow(
    @ColumnInfo(name = "list_id") val listId: String,
    @ColumnInfo(name = "game_id") val gameId: Long,
    val present: Boolean,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "server_present") val serverPresent: Boolean,
    @ColumnInfo(name = "server_added_at") val serverAddedAt: Long?,
    @ColumnInfo(name = "seen_generation") val seenGeneration: Long,
    /**
     * Whether the server has ever delivered or answered with this game on this list, live or removed. Unlike
     * [serverPresent] it survives a removal, so a change sent later says `known`. Once set it is never cleared: a row
     * that is deleted starts again at false.
     */
    @ColumnInfo(name = "server_seen", defaultValue = "0") val serverSeen: Boolean = false,
)

/** One unsent change, the newest intent for its entity. */
@Entity(
    tableName = "pending_changes",
    primaryKeys = ["kind", "entity_key"],
    indices = [Index(value = ["next_attempt_at", "seq"])],
)
internal data class PendingRow(
    /** [KIND_ENTRY], [KIND_LIST], or [KIND_LIST_ITEM]. */
    val kind: String,
    /** The game ID, the list ID, or `listId/gameId`. */
    @ColumnInfo(name = "entity_key") val entityKey: String,
    @ColumnInfo(name = "list_id") val listId: String?,
    @ColumnInfo(name = "game_id") val gameId: Long?,
    /** JSON object of the fields to set. */
    val fields: String,
    val removed: Boolean,
    @ColumnInfo(name = "modified_at") val modifiedAt: Long,
    /** Grows with every local change merged into the row. */
    val revision: Long,
    /**
     * The newest revision sent whose answer has not been applied: in flight, or applied by a server whose answer was
     * lost. Only an answer for this change clears it. A change with a mark is never dropped as a no-op, because the
     * server may hold the revision the shadow does not yet show.
     */
    @ColumnInfo(name = "sent_revision") val sentRevision: Long?,
    val attempts: Int,
    @ColumnInfo(name = "next_attempt_at") val nextAttemptAt: Long,
    /** The order of first creation, so a list is made before games are put on it. */
    val seq: Long,
)

internal const val KIND_ENTRY = "entry"
internal const val KIND_LIST = "list"
internal const val KIND_LIST_ITEM = "list_item"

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
