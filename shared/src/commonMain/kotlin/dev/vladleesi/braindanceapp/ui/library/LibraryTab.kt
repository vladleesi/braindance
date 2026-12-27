// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection

/** The three parts of the Library the player switches between. */
internal enum class LibraryTab(
    val section: LibrarySection,
) {
    Collection(LibrarySection.All),
    Wishlist(LibrarySection.Wishlist),
    Lists(LibrarySection.Lists),
}
