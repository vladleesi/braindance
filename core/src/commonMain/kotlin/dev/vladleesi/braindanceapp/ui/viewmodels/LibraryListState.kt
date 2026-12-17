// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.repository.LibrarySummary
import dev.vladleesi.braindanceapp.data.repository.ListHeader

/** What a list's page shows. */
data class LibraryListState(
    val account: LibraryAccount,
    val listId: String,
    /** The list as the memory has it, with an edit still being saved, or as its first page read it. */
    val header: ListHeader?,
    /** The overview, for the side column and the limits. */
    val summary: LibrarySummary?,
    /** The list is unknown, deleted, or another account's, which all look the same. */
    val notFound: Boolean,
    val pager: PagerState<LibraryItem>,
)
