// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A game an undo left as it is. A null [status] means it is no longer in the library. */
@Serializable
class KeptGame(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    val status: String?,
    val game: LibraryGame? = null,
)
