// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
