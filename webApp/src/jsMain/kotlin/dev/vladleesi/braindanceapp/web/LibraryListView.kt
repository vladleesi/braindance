// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryListState
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlin.js.JsExport

/**
 * One of the player's lists. [header] is null until it is known. [notFound] is true for a list that is unknown,
 * deleted, or another account's, which all look the same.
 */
@JsExport
class LibraryListView internal constructor(
    state: LibraryListState,
    context: ViewContext,
) {
    val account: LibraryAccountKind = state.account.toKind()
    val header: ListHeaderView? =
        state.header?.let {
            ListHeaderView(it.id, it.name, it.description, it.gameCount, it.gameCount.withThousandsSeparators())
        }
    val overview: OverviewView? = state.summary?.let(::OverviewView)
    val notFound: Boolean = state.notFound
    val results: LibraryResults = LibraryResults(state.pager, context)
}
