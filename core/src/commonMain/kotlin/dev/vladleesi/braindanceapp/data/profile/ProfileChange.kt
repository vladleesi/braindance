// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Fields to change on the player's profile. A null property is left out and keeps the stored value, and a
 * [kotlinx.serialization.json.JsonNull] clears the display name or the bio. The backend refuses every other field.
 */
@Serializable
data class ProfileChange(
    val handle: String? = null,
    @SerialName("display_name") val displayName: JsonElement? = null,
    val bio: JsonElement? = null,
    @SerialName("public_profile") val publicProfile: Boolean? = null,
    @SerialName("show_games") val showGames: Boolean? = null,
    @SerialName("show_wishlist") val showWishlist: Boolean? = null,
)
