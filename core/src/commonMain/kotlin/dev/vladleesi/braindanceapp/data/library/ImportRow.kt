// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** [fromWishlist] is true only when the player saw that the game leaves the wishlist. */
@Serializable
class ImportRow(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    val status: String,
    @SerialName("from_wishlist") val fromWishlist: Boolean? = null,
)
