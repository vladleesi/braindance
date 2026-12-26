// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ListGame(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    @SerialName("added_at") val addedAt: String,
    /** The game's status in the library, `wishlist` included, or null when it is not in the library. */
    @SerialName("library_status") val libraryStatus: String? = null,
    val game: LibraryGame? = null,
)
