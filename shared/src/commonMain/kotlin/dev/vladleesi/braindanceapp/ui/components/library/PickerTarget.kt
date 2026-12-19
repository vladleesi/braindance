// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import dev.vladleesi.braindanceapp.data.repository.GameStanding

/**
 * The game a picker is open for. [expected] is where the opener showed it, so the footer has its right shape before
 * the read answers. [opener] is what takes focus back when the picker closes.
 */
internal data class PickerTarget(
    val gameId: Long,
    val title: String?,
    val coverUrl: String?,
    val adult: Boolean,
    val expected: GameStanding?,
    val opener: FocusRequester?,
)
