// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** One page of a list's games. */
data class ListRequest(
    val listId: String,
    val sort: LibrarySort,
    val query: String?,
    val cursor: String?,
)
