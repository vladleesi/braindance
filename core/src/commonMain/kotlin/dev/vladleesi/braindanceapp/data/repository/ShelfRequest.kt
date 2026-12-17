// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import dev.vladleesi.braindanceapp.data.library.LibraryStatus

/** One page of a shelf: the collection, narrowed to [status] when set, or the wishlist. */
data class ShelfRequest(
    val wishlist: Boolean,
    val status: LibraryStatus?,
    val sort: LibrarySort,
    val query: String?,
    val cursor: String?,
)
