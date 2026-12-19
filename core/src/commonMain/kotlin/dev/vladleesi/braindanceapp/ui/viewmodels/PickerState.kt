// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryCaps

/** What the picker shows for the game it is open for. */
sealed interface PickerState {
    data object Closed : PickerState

    /** The game's standing or the lists are being read. */
    data class Loading(
        val gameId: Long,
    ) : PickerState

    /** Reading failed: the picker offers to try again. */
    data class Failed(
        val gameId: Long,
    ) : PickerState

    /**
     * [standing] decides what the status radios show. [lists] are the player's lists in creation order, and
     * [canCreateList] is false once the account's list limit is reached, with [caps] naming it.
     */
    data class Open(
        val gameId: Long,
        val standing: GameStanding,
        val lists: List<PickerList>,
        val canCreateList: Boolean,
        val caps: LibraryCaps,
    ) : PickerState
}
