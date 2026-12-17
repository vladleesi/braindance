// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import kotlin.js.JsExport

/**
 * The collection and lists picker, opened for one game at a time. It belongs to the screen that shows it, and is
 * disposed with it, but every choice is saved in the background even then. Its commands do nothing once disposed.
 * It follows its own view model, so its views stop when that one is cleared, whatever the screen's scope does.
 */
@JsExport
class CollectionPicker internal constructor(
    private val viewModel: CollectionPickerViewModel,
    private val isDisposed: () -> Boolean,
) {
    private val view = DerivedView(viewModel.state.value, ::PickerView)

    val state: Observable<PickerView> = view.observable

    init {
        view.follow(viewModel.viewModelScope, viewModel.state)
    }

    /** Opens the picker for the game [gameId] and reads where it stands and the lists. */
    fun open(gameId: Int) {
        if (!isDisposed() && gameId.isWholeId()) viewModel.open(gameId.toLong())
    }

    fun close() {
        if (!isDisposed()) viewModel.close()
    }

    /** Reads again after a failure. */
    fun retry() {
        if (!isDisposed()) viewModel.retry()
    }

    /** Puts the game in the collection with [status], or moves it there from the wishlist. */
    fun pickStatus(status: LibraryStatusKey) {
        if (!isDisposed()) viewModel.pickStatus(status.toStatus())
    }

    fun removeFromCollection() {
        if (!isDisposed()) viewModel.removeFromCollection()
    }

    fun removeFromWishlist() {
        if (!isDisposed()) viewModel.removeFromWishlist()
    }

    fun toggleList(id: String) {
        if (!isDisposed()) viewModel.toggleList(id)
    }

    /** Makes a list and puts the game on it. Returns what is wrong with [name], or null when the list is on its way. */
    fun createList(name: String): ListProblemKey? =
        if (isDisposed()) ListProblemKey.NotAvailable else viewModel.createList(name)?.toKey()
}
