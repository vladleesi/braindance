// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.library.StatusCounts
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A public profile's header and first screen in one answer. [games] and [wishlist] are left out when the owner keeps
 * them off. [joined] is the UTC month the account was made, `YYYY-MM`.
 */
@Serializable
data class PublicProfile(
    val handle: String,
    @SerialName("display_name") val displayName: String?,
    val bio: String?,
    val joined: String,
    val games: Games? = null,
    val wishlist: Wishlist? = null,
    val lists: Lists,
) {
    @Serializable
    data class Games(
        val counts: StatusCounts,
        val playing: List<PublicGame>,
        val completed: List<PublicGame>,
    )

    @Serializable
    data class Wishlist(
        val count: Int,
        val items: List<PublicGame>,
    )

    @Serializable
    data class Lists(
        val count: Int,
        val items: List<PublicListCard>,
    )
}
