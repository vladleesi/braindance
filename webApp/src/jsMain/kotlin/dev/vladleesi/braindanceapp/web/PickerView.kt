// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.ui.viewmodels.PickerState
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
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
