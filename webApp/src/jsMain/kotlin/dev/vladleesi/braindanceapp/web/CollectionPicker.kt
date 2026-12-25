// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.ui.library.CollectionPickerViewModel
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

    /**
     * Opens the picker for the game [gameId] and reads where it stands and the lists. [standing] and [status] are where
     * the screen showed the game, which makes the picker ready at once: without them it waits for the read.
     */
    fun open(
        gameId: Int,
        standing: StandingKind? = null,
        status: LibraryStatusKey? = null,
    ) {
        if (!isDisposed() && gameId.isWholeId()) viewModel.open(gameId.toLong(), expectedStanding(standing, status))
    }

    /** Starts reading what the picker for [gameId] will show, for a player about to open it. */
    fun prefetch(gameId: Int) {
        if (!isDisposed() && gameId.isWholeId()) viewModel.prefetch(gameId.toLong())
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

    /** Takes the game off the list [id], which the screen showed it on, without waiting for the game's lists. */
    fun removeFromList(id: String) {
        if (!isDisposed()) viewModel.removeFromList(id)
    }

    /** Makes a list and puts the game on it. Returns what is wrong with [name], or null when the list is on its way. */
    fun createList(name: String): ListProblemKey? =
        if (isDisposed()) ListProblemKey.NotAvailable else viewModel.createList(name)?.toKey()
}

/**
 * Where a screen showed a game, as the picker takes it. A collection game with a status this app does not know is
 * none.
 */
private fun expectedStanding(
    standing: StandingKind?,
    status: LibraryStatusKey?,
): GameStanding? =
    when (standing) {
        null -> null
        StandingKind.NotInLibrary -> GameStanding.NotInLibrary
        StandingKind.OnWishlist -> GameStanding.OnWishlist
        StandingKind.InCollection ->
            status?.toStatus()?.takeIf { it != LibraryStatus.Wishlist }?.let { GameStanding.InCollection(it) }
    }
