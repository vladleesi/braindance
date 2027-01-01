// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.games.KnownGames
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.ui.library.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryScreenState
import dev.vladleesi.braindanceapp.ui.library.LibraryViewModel
import kotlin.js.JsExport

/** One part of the library, loaded when the account is known. Its [picker] belongs to this screen. */
@JsExport
class LibraryScreen internal constructor(
    section: LibrarySection,
    repository: LibraryRepository,
    known: KnownGames,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("library") { LibraryViewModel(section.toCore(), repository, known) }
    private val view = DerivedView(viewModel.state.value, ::toView)

    val state: Observable<LibraryView> = view.observable
    val picker: CollectionPicker =
        CollectionPicker(
            scope.viewModel("picker") { CollectionPickerViewModel(repository) },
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

    /** Says that the page left the screen, so that it reads nothing until [revalidate]. */
    fun hide() {
        if (!scope.disposed) viewModel.hide()
    }

    /** Makes a list. Returns its address when it is on its way, or what is wrong with the values. */
    fun createList(
        name: String,
        description: String,
        isPublic: Boolean = false,
    ): NewListView =
        if (scope.disposed) {
            NewListView(null, ListProblemKey.NotAvailable, null)
        } else {
            viewModel.createList(name, description, isPublic).toView()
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

    private fun toView(state: LibraryScreenState): LibraryView = LibraryView(state)
}
