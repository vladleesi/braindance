// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import dev.vladleesi.braindanceapp.data.library.LibraryStatus

/** The counts and lists of the whole library. [counts] has an entry for each collection status. */
data class LibrarySummary(
    val counts: Map<LibraryStatus, Int>,
    val collectionTotal: Int,
    val wishlistCount: Int,
    val lists: List<ListSummary>,
    val caps: LibraryCaps,
)
