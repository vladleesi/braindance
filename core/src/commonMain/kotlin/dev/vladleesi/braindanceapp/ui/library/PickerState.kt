// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryCaps

/** What the picker shows for the game it is open for. */
sealed interface PickerState {
    data object Closed : PickerState

    /** Where the game stands is being read, because the screen that opened the picker did not know. */
    data class Loading(
        val gameId: Long,
    ) : PickerState

    /** Reading failed: the picker offers to try again. */
    data class Failed(
        val gameId: Long,
    ) : PickerState

    /**
     * [standing] decides what the status radios show, and they can be used at once. [lists] are the player's lists in
     * creation order, ticked for the ones the game is on. [listsKnown] is false while the lists or the game's place on
     * them are still being read: then no list can be ticked, and [lists] has every list already known, none ticked, so
     * the picker can keep their room. [caps] is null until the lists are read, and [listsFailed] is set when reading
     * them failed. [canCreateList] is false once the account's list limit is reached, with [caps] naming it.
     */
    data class Open(
        val gameId: Long,
        val standing: GameStanding,
        val lists: List<PickerList>,
        val listsKnown: Boolean,
        val listsFailed: Boolean,
        val canCreateList: Boolean,
        val caps: LibraryCaps?,
    ) : PickerState
}
