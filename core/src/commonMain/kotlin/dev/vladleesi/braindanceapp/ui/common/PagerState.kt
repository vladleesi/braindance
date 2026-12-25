// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.common

import dev.vladleesi.braindanceapp.data.library.LibrarySort

/**
 * The loaded games of a shelf or list with the sort and search that produced them. [items] keeps showing while a new
 * sort or search loads ([reloading]), and while a background reload runs or has failed ([reloadFailed]).
 */
data class PagerState<T>(
    val sort: LibrarySort,
    /** What the search field holds, as typed. */
    val searchText: String,
    /** The cleaned search that [items] answer, or null for none. */
    val query: String?,
    val phase: PagerPhase,
    val items: List<T>,
    val total: Int,
    val more: PagerMore,
    val reloading: Boolean,
    val reloadFailed: Boolean,
)

/** The same state with each item turned into another by [transform]. */
internal fun <T, R> PagerState<T>.mapItems(transform: (T) -> R): PagerState<R> =
    PagerState(sort, searchText, query, phase, items.map(transform), total, more, reloading, reloadFailed)
