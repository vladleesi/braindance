// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One game of a batch. [fromWishlist] is true only when the player saw that the game leaves the wishlist, and
 * [keepStatus] when the player's file or list said nothing about the status. A field left out is not written.
 */
@Serializable
class ImportRow(
    @SerialName("igdb_game_id") val igdbGameId: Long,
    val status: String,
    @SerialName("from_wishlist") val fromWishlist: Boolean? = null,
    val rating: String? = null,
    val hours: Double? = null,
    @SerialName("platform_id") val platformId: Int? = null,
    @SerialName("started_on") val startedOn: String? = null,
    @SerialName("finished_on") val finishedOn: String? = null,
    val notes: String? = null,
    @SerialName("owned_copy") val ownedCopy: OwnedCopy? = null,
    @SerialName("all_achievements") val allAchievements: Boolean? = null,
    @SerialName("keep_status") val keepStatus: Boolean? = null,
)
