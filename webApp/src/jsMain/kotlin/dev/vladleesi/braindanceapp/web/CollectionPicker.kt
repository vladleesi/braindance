// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.PickerState
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlinx.coroutines.CoroutineScope
import kotlin.js.JsExport

/** What the picker shows for the game it is open for. */
@JsExport
class PickerView internal constructor(
    state: PickerState,
) {
    val kind: PickerKind =
        when (state) {
            PickerState.Closed -> PickerKind.Closed
            is PickerState.Loading -> PickerKind.Loading
            is PickerState.Failed -> PickerKind.Failed
            is PickerState.Open -> PickerKind.Open
        }
    private val open: PickerState.Open? = state as? PickerState.Open
    val standing: StandingKind? = open?.standing?.toKind()

    /** The status that is set, or null when none is, or for a status this app does not know. */
    val status: LibraryStatusKey? = (open?.standing as? GameStanding.InCollection)?.status?.toKey()
    val lists: Array<PickerListView> =
        open
            ?.lists
            ?.map {
                PickerListView(
                    it.list.id,
                    it.list.name,
                    it.list.gameCount,
                    it.list.gameCount.withThousandsSeparators(),
                    it.ticked,
                )
            }.orEmpty()
            .toTypedArray()

    /** False when the player has all the lists they can make. */
    val canCreateList: Boolean = open?.canCreateList ?: false
    val maxLists: Int? = open?.caps?.lists
    val maxGamesPerList: Int? = open?.caps?.gamesPerList
}

/**
 * The collection and lists picker, opened for one game at a time. It belongs to the screen that shows it, and is
 * disposed with it, but every choice is saved in the background even then. Its commands do nothing once disposed.
 */
@JsExport
class CollectionPicker internal constructor(
    private val viewModel: CollectionPickerViewModel,
    scope: CoroutineScope,
    private val isDisposed: () -> Boolean,
) {
    private val view = DerivedView(viewModel.state.value, ::PickerView)

    val state: Observable<PickerView> = view.observable

    init {
        view.follow(scope, viewModel.state)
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
