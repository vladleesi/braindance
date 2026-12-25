// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

import dev.vladleesi.braindanceapp.data.library.StatusCounts

/**
 * A public profile's first screen. [games] and [wishlist] are null when the owner keeps them off, and the page then
 * leaves out the tab and its section.
 */
data class ProfileOverview(
    val header: ProfileHeader,
    val games: Games?,
    val wishlist: Wishlist?,
    val listCount: Int,
    val lists: List<ProfileList>,
) {
    data class Games(
        val counts: StatusCounts,
        val playing: List<ProfileGame>,
        val completed: List<ProfileGame>,
    )

    data class Wishlist(
        val count: Int,
        val games: List<ProfileGame>,
    )
}
