// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** One page of a shelf: the collection, narrowed to [status] when set, or the wishlist. */
data class ShelfRequest(
    val wishlist: Boolean,
    val status: LibraryStatus?,
    val sort: LibrarySort,
    val query: String?,
    val cursor: String?,
    /** How many games of this shelf show already, so that a read of the first page can bring all of them again. */
    val shown: Int = 0,
)
