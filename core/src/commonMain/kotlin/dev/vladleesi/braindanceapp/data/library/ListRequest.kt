// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** One page of a list's games. */
data class ListRequest(
    val listId: String,
    val sort: LibrarySort,
    val query: String?,
    val cursor: String?,
)
