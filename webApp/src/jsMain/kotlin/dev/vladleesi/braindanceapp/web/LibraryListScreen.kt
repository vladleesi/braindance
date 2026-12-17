// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryListState
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryListViewModel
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

/** One list's page: its games, and edit and delete. Its [picker] belongs to this screen. */
@JsExport
class LibraryListScreen internal constructor(
    listId: String,
    repository: LibraryRepository,
    private val context: ViewContext,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("list") { LibraryListViewModel(listId, repository) }
    private val view = DerivedView(viewModel.state.value, ::toView)

    val state: Observable<LibraryListView> = view.observable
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

    /** Saves a new name and description. Returns what is wrong with them, or null when they are on their way. */
    fun edit(
        name: String,
        description: String,
    ): ListProblemKey? = if (scope.disposed) ListProblemKey.NotAvailable else viewModel.edit(name, description)?.toKey()

    /** Deletes the list for good. The page asks first, and goes elsewhere once this is called. */
    fun delete() {
        if (!scope.disposed) viewModel.delete()
    }

    fun dispose() = scope.dispose()

    private fun toView(state: LibraryListState): LibraryListView = LibraryListView(state, context)
}
