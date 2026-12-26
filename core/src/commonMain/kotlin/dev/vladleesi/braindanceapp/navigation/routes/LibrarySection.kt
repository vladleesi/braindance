// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation.routes

/** A part of the library that has an address of its own. */
enum class LibrarySection(
    /** The address, which the web app also serves as a page file. */
    val path: String,
) {
    /** Every game in the collection, whatever its status. */
    All("/library"),
    Playing("/library/playing"),
    Completed("/library/completed"),
    Backlog("/library/backlog"),
    Paused("/library/paused"),
    Dropped("/library/dropped"),
    Wishlist("/library/wishlist"),

    /** The overview of the player's lists. */
    Lists("/library/lists"),
}
