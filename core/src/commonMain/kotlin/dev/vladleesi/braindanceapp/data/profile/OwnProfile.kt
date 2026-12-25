// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

/**
 * The player's own profile settings. [handle] is null until they choose a username. [isHidden] is true when moderation
 * hid the profile, so it cannot be turned on.
 */
data class OwnProfile(
    val handle: String?,
    val displayName: String?,
    val bio: String?,
    val isPublic: Boolean,
    val showsGames: Boolean,
    val showsWishlist: Boolean,
    val isHidden: Boolean,
)
