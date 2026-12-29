// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibrarySummary
import dev.vladleesi.braindanceapp.data.library.ListHeader
import dev.vladleesi.braindanceapp.ui.common.PagerState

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
    /**
     * The player's username when this list is public and so is their profile: the list then has a public address, which
     * Share gives. Null when it is private, the profile is off, or the answer is not in yet.
     */
    val publicHandle: String? = null,
    /** Grows whenever another account signs in. */
    val accountChanges: Int = 0,
) {
    /** What the list's public address holds in place of its whole ID: [LibrarySummary.linkId], or the whole ID. */
    val linkId: String get() = summary?.linkId(listId) ?: listId
}
