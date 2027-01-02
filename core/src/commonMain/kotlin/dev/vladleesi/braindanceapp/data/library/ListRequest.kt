// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** One page of a list's games. */
data class ListRequest(
    val listId: String,
    val sort: LibrarySort,
    val query: String?,
    val cursor: String?,
    /** How many games of this list show already, so that a read of the first page can bring all of them again. */
    val shown: Int = 0,
)
