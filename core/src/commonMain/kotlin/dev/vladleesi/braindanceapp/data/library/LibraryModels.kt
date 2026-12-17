// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.models.games.Cover
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// Wire models for the backend's library routes (docs/openapi.json, under /v1/me). Repositories map them to domain
// types, and UI state never holds them. Statuses and other open lists stay strings, so a value from a newer API
// decodes.

/** Where a game is in the library. [apiName] is the wire value. */
enum class LibraryStatus(
    val apiName: String,
) {
    Playing("playing"),
    Completed("completed"),
    Backlog("backlog"),
    Paused("paused"),
    Dropped("dropped"),
    Wishlist("wishlist"),
    ;

    companion object {
        /** The collection's statuses in the order screens list them. The wishlist is a shelf of its own. */
        val collection: List<LibraryStatus> = listOf(Playing, Completed, Backlog, Paused, Dropped)

        /** The status named [apiName], or null for one this client does not know: show the game without a label. */
        fun fromApiName(apiName: String?): LibraryStatus? = entries.firstOrNull { it.apiName == apiName }
    }
}

/** A game's facts as library screens show them. Adult games have no cover. */
@Serializable
data class LibraryGame(
    @SerialName("igdb_game_id") val igdbGameId: Long? = null,
    val name: String,
    val cover: Cover? = null,
    val release: GameRelease? = null,
    val adult: Boolean,
)

/** A release date and what it means: [precision] is `day`, `month`, `quarter`, or `year`. [date] starts the period. */
@Serializable
data class GameRelease(
    val date: String,
    val precision: String,
)

@Serializable
data class LibraryEntry(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    val status: String? = null,
    val rating: String? = null,
    val hours: Double? = null,
    @SerialName("platform_id") val platformId: Int? = null,
    @SerialName("started_on") val startedOn: String? = null,
    @SerialName("finished_on") val finishedOn: String? = null,
    val notes: String? = null,
    val removed: Boolean,
    val version: Long,
    @SerialName("added_at") val addedAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

/**
 * Fields to set on an entry. A null property is left out of the request and keeps the stored value, and [JsonNull]
 * clears it. Creating an entry needs [status].
 */
@Serializable
data class LibraryEntryChange(
    val status: JsonElement? = null,
    val rating: JsonElement? = null,
    val hours: JsonElement? = null,
    @SerialName("platform_id") val platformId: JsonElement? = null,
    @SerialName("started_on") val startedOn: JsonElement? = null,
    @SerialName("finished_on") val finishedOn: JsonElement? = null,
    val notes: JsonElement? = null,
)

/**
 * A list, or the tombstone of one deleted for good. A tombstone has [deleted] true, no [name] or [description], and no
 * games: drop the list and its games, and expect no removals of them.
 */
@Serializable
data class LibraryList(
    val id: String,
    /** Null only on a deleted list. */
    val name: String? = null,
    val description: String? = null,
    @SerialName("game_count") val gameCount: Int,
    val deleted: Boolean,
    val version: Long,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class ListItem(
    @SerialName("list_id") val listId: String,
    @SerialName("igdb_game_id") val igdbGameId: Long,
    @SerialName("added_at") val addedAt: String,
    val removed: Boolean,
)

@Serializable
data class StatusCounts(
    val total: Int,
    val playing: Int,
    val completed: Int,
    val backlog: Int,
    val paused: Int,
    val dropped: Int,
)

/** What one account may hold. The server enforces it and answers 409 past it. */
@Serializable
data class LibraryLimits(
    val games: Int,
    val lists: Int,
    @SerialName("games_per_list") val gamesPerList: Int,
    @SerialName("list_games_total") val listGamesTotal: Int,
)

@Serializable
data class OverviewList(
    val id: String,
    val name: String,
    val description: String? = null,
    @SerialName("game_count") val gameCount: Int,
    val deleted: Boolean,
    val version: Long,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    /** Up to four covers of the list's first games that have one. */
    val covers: List<Cover>,
)

@Serializable
data class LibraryOverview(
    val collection: StatusCounts,
    val wishlist: Int,
    val lists: List<OverviewList>,
    val limits: LibraryLimits,
)

@Serializable
data class ShelfItem(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    val status: String? = null,
    @SerialName("added_at") val addedAt: String,
    val version: Long,
    /** Null when IGDB no longer knows the game. */
    val game: LibraryGame? = null,
)

@Serializable
data class ShelfPage(
    val items: List<ShelfItem>,
    val total: Long,
    @SerialName("next_cursor") val nextCursor: String? = null,
)

@Serializable
data class ListGame(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    @SerialName("added_at") val addedAt: String,
    /** The game's status in the library, `wishlist` included, or null when it is not in the library. */
    @SerialName("library_status") val libraryStatus: String? = null,
    val game: LibraryGame? = null,
)

/** A page of a list's games. [list] is set on the first page only. */
@Serializable
data class ListGamesPage(
    val list: LibraryList? = null,
    val items: List<ListGame>,
    val total: Long,
    @SerialName("next_cursor") val nextCursor: String? = null,
)

@Serializable
data class GameStateEntry(
    val status: String? = null,
    @SerialName("added_at") val addedAt: String,
    val version: Long,
)

/** Whether a game is in the library, and on which lists. */
@Serializable
data class GameState(
    val entry: GameStateEntry? = null,
    @SerialName("list_ids") val listIds: List<String>,
)

/** The answer to adding a game to a list: the item, and the list's game count now. */
@Serializable
data class ListGameAdded(
    @SerialName("list_id") val listId: String,
    @SerialName("igdb_game_id") val igdbGameId: Long,
    @SerialName("added_at") val addedAt: String,
    val removed: Boolean,
    @SerialName("game_count") val gameCount: Int,
)

/** Changes after a change number across entries, lists, and games on lists, with the summaries of their games. */
@Serializable
data class LibraryChanges(
    val entries: List<LibraryEntry>,
    val lists: List<LibraryList>,
    @SerialName("list_items") val listItems: List<ListItem>,
    val games: List<LibraryGame>,
    val cursor: String,
    @SerialName("has_more") val hasMore: Boolean,
)

@Serializable
data class NewList(
    val id: String,
    val name: String,
    val description: String? = null,
)

/** Fields to change on a list. A null property is left out and keeps the stored value, and [JsonNull] clears one. */
@Serializable
data class ListChange(
    val name: JsonElement? = null,
    val description: JsonElement? = null,
)

@Serializable
data class AddListGame(
    @SerialName("igdb_game_id") val igdbGameId: Long,
)

/**
 * One offline change. [kind] is `entry` (or left out), `list`, or `list_item`. An entry change names [igdbGameId], a
 * list change [id], and a list item change [listId] and [igdbGameId]. [fields] and [removed] say what changed.
 */
@Serializable
data class SyncChange(
    val kind: String? = null,
    @SerialName("igdb_game_id") val igdbGameId: Long? = null,
    val id: String? = null,
    @SerialName("list_id") val listId: String? = null,
    @SerialName("modified_at") val modifiedAt: String,
    val fields: JsonObject? = null,
    val removed: Boolean? = null,
    /**
     * `true` when this device has already had the entry, list, or list item from the server, so that the server, which
     * no longer holds it, knows it was deleted. Never `false`: it is left out, and the server reads that as false.
     */
    val known: Boolean? = null,
)

@Serializable
data class SyncRequest(
    val changes: List<SyncChange>,
)

/** What the server did with one change: [outcome] is `applied`, `ignored`, `rejected` (see [error]), or `deferred`. */
@Serializable
data class SyncChangeResult(
    val kind: String,
    @SerialName("igdb_game_id") val igdbGameId: Long? = null,
    val id: String? = null,
    @SerialName("list_id") val listId: String? = null,
    val outcome: String,
    val error: String? = null,
    val entry: LibraryEntry? = null,
    val list: LibraryList? = null,
    val item: ListItem? = null,
)

@Serializable
data class SyncResponse(
    val results: List<SyncChangeResult>,
)
