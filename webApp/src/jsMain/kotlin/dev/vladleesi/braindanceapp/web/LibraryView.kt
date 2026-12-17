// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryScreenState
import kotlin.js.JsExport

/**
 * A part of the library: the collection, one status, the wishlist, or the overview of lists. [results] is null on the
 * overview of lists. [overview] is null until the counts are read, and [overviewFailed] says they could not be.
 */
@JsExport
class LibraryView internal constructor(
    state: LibraryScreenState,
    context: ViewContext,
) {
    val account: LibraryAccountKind = state.account.toKind()
    val section: LibrarySection = state.section.toFacade()
    val overview: OverviewView? = state.summary?.let(::OverviewView)
    val overviewFailed: Boolean = state.summaryFailed
    val results: LibraryResults? = state.pager?.let { LibraryResults(it, context) }
}
