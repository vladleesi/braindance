// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.common.PagerMore
import dev.vladleesi.braindanceapp.ui.common.PagerPhase
import dev.vladleesi.braindanceapp.ui.common.PagerState
import dev.vladleesi.braindanceapp.ui.library.LibraryItem
import dev.vladleesi.braindanceapp.utils.currentLocalDate
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlinx.datetime.LocalDate
import kotlin.js.JsExport

/** The loaded games of a shelf or list, with the search and sort that produced them. */
@JsExport
class LibraryResults internal constructor(
    state: PagerState<LibraryItem>,
    today: LocalDate = currentLocalDate(),
) {
    val phase: LoadStatus =
        when (state.phase) {
            PagerPhase.Loading -> LoadStatus.Loading
            is PagerPhase.Failed -> LoadStatus.Failed
            PagerPhase.Ready -> if (state.items.isEmpty()) LoadStatus.Empty else LoadStatus.Ready
        }
    val error: ErrorKind? = (state.phase as? PagerPhase.Failed)?.failure?.toErrorKind()
    val cards: Array<LibraryCard> = state.items.map { LibraryCard(it, today) }.toTypedArray()
    val total: Int = state.total
    val totalText: String = state.total.withThousandsSeparators()
    val loadedCount: Int = state.items.size
    val loadedCountText: String = state.items.size.withThousandsSeparators()
    val more: MoreKind =
        when (state.more) {
            PagerMore.None -> MoreKind.None
            PagerMore.Available -> MoreKind.Available
            PagerMore.Loading -> MoreKind.Loading
            is PagerMore.Failed -> MoreKind.Failed
        }
    val moreError: ErrorKind? = (state.more as? PagerMore.Failed)?.failure?.toErrorKind()

    /** A new sort or search is loading behind the cards that show. */
    val reloading: Boolean = state.reloading

    /** A reload behind the page failed, and the page kept what it showed. */
    val reloadFailed: Boolean = state.reloadFailed
    val sort: LibrarySortKey = state.sort.toKey()

    /** What the search field holds. */
    val searchText: String = state.searchText

    /** The cleaned search the cards answer, or null when there is none. */
    val query: String? = state.query
}
