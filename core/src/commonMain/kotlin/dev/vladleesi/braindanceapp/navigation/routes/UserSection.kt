// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation.routes

import kotlinx.serialization.Serializable

/** A part of someone's public profile that has an address of its own, after `/u/{handle}`. */
@Serializable
enum class UserSection(
    /** What follows the handle in the address: nothing for the overview. */
    val suffix: String,
) {
    Overview(""),
    Games("/games"),
    Wishlist("/wishlist"),

    /** The profile's lists. One of them opens under this part, by its ID. */
    Lists("/lists"),
}
