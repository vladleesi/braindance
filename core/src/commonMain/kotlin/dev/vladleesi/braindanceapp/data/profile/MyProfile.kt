// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The signed-in player's own profile settings, as the backend stores them. A player who never chose a username has a
 * null [handle] and every switch off. [hidden] is true when moderation hid the profile.
 */
@Serializable
data class MyProfile(
    val handle: String?,
    @SerialName("display_name") val displayName: String?,
    val bio: String?,
    @SerialName("public_profile") val publicProfile: Boolean,
    @SerialName("show_games") val showGames: Boolean,
    @SerialName("show_wishlist") val showWishlist: Boolean,
    val hidden: Boolean,
)
