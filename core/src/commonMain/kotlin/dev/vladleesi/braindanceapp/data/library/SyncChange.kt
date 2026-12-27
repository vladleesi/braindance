// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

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
