// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** A page of a list's games, and the list itself on the first page. */
data class ListGamesResult(
    val header: ListHeader?,
    val page: LibraryPage<ListEntry>,
)
