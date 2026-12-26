// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The counts and lists of the whole library. [counts] has an entry for each collection status. */
data class LibrarySummary(
    val counts: Map<LibraryStatus, Int>,
    val collectionTotal: Int,
    val wishlistCount: Int,
    val lists: List<ListSummary>,
    val caps: LibraryCaps,
)
