// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import dev.vladleesi.braindanceapp.data.library.GameStanding

/**
 * The game a picker is open for. [expected] is where the opener showed it, which makes the picker ready at once: its
 * statuses can be used while the game's lists are read. [opener] is what takes focus back when the picker closes.
 */
internal data class PickerTarget(
    val gameId: Long,
    val title: String?,
    val coverUrl: String?,
    val adult: Boolean,
    val expected: GameStanding?,
    val opener: FocusRequester?,
    /** The list the game was shown on, when the picker opened there: the picker starts with taking it off that list. */
    val fromList: PickerListRef? = null,
    /** The part of the picker to show: all of it from a library row, the statuses or the lists from a game's row. */
    val part: PickerPart = PickerPart.All,
)

/** A list by its ID and its name, as the screen that opened the picker showed it. */
internal data class PickerListRef(
    val id: String,
    val name: String,
)
