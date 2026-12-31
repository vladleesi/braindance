// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.ListDraft
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.ui.library.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryListState
import dev.vladleesi.braindanceapp.ui.library.LibraryListViewModel
import kotlin.js.JsExport

/** One list's page: its games, and edit and delete. Its [picker] belongs to this screen. */
@JsExport
class LibraryListScreen internal constructor(
    private val listId: String,
    repository: LibraryRepository,
    private val saver: RemoteLibraryRepository,
    profiles: ProfileRepository,
    private val origins: WebOrigins,
) {
    private val scope = HolderScope()
    private val viewModel = scope.viewModel("list") { LibraryListViewModel(listId, repository, profiles = profiles) }
    private val view = DerivedView(viewModel.state.value, ::toView)

    val state: Observable<LibraryListView> = view.observable
    val picker: CollectionPicker =
        CollectionPicker(
            scope.viewModel("picker") { CollectionPickerViewModel(repository) },
            isDisposed = { scope.disposed },
        )

    init {
        viewModel.load()
        view.follow(viewModel.viewModelScope, viewModel.state)
    }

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

    /**
     * Saves the fields the form touched (a null field was left alone) of the list as the form [saved] it, and calls
     * [done] with how it ended. The save goes on when the form is closed or the page is left, and a change of account
     * stops it.
     */
    fun save(
        saved: ListHeaderView,
        name: String?,
        description: String?,
        isPublic: Boolean?,
        done: (ListSaveView) -> Unit,
    ) {
        if (scope.disposed) return
        saver.saveList(listId, saved.header, ListDraft(name, description, isPublic)) { done(ListSaveView(it)) }
    }

    /** Deletes the list for good. The page asks first, and goes elsewhere once this is called. */
    fun delete() {
        if (!scope.disposed) viewModel.delete()
    }

    fun dispose() = scope.dispose()

    private fun toView(state: LibraryListState): LibraryListView = LibraryListView(state, origins)
}
