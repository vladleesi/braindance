// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** A page of a list's games, and the list itself on the first page. */
data class ListGamesResult(
    val header: ListHeader?,
    val page: LibraryPage<ListEntry>,
)
