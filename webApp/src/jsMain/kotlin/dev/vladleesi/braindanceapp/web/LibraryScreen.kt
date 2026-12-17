// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryScreenState
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryViewModel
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

/** One part of the library, loaded when the account is known. Its [picker] belongs to this screen. */
@JsExport
class LibraryScreen internal constructor(
    section: LibrarySection,
    repository: LibraryRepository,
    private val context: ViewContext,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("library") { LibraryViewModel(section.toCore(), repository) }
    private val view = DerivedView(viewModel.state.value, ::toView)

    val state: Observable<LibraryView> = view.observable
    val picker: CollectionPicker =
        CollectionPicker(
            scope.viewModel("picker") { CollectionPickerViewModel(repository) },
            viewModel.viewModelScope,
            isDisposed = { scope.disposed },
        )

    init {
        viewModel.load()
        view.follow(viewModel.viewModelScope, viewModel.state)
    }

    /** Reads the counts again, and the games when something changed, for a page that is shown again. */
    fun revalidate() {
        if (!scope.disposed) viewModel.revalidate()
    }

    /** Makes a list. Returns its address when it is on its way, or what is wrong with the values. */
    fun createList(
        name: String,
        description: String,
    ): NewListView =
        if (scope.disposed) {
            NewListView(null, ListProblemKey.NotAvailable, null)
        } else {
            viewModel.createList(name, description).toView()
        }

    fun setSort(sort: LibrarySortKey) {
        if (!scope.disposed) viewModel.setSort(sort.toSort())
    }

    fun setSearch(text: String) {
        if (!scope.disposed) viewModel.setSearch(text)
    }

    fun loadMore() {
        if (!scope.disposed) viewModel.loadMore()
    }

    fun retry() {
        if (!scope.disposed) viewModel.retry()
    }

    fun dispose() = scope.dispose()

    private fun toView(state: LibraryScreenState): LibraryView = LibraryView(state, context)
}
