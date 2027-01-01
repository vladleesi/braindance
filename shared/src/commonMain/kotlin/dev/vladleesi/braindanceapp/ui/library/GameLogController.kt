// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.ui.game.GameDetailsState
import dev.vladleesi.braindanceapp.ui.game.GameDetailsViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * What a game's page keeps of the player's log: its view model and the line's focus. It reads no state itself, so the
 * line and the editor each redraw in their own scope.
 */
@Stable
internal class GameLogController(
    val model: GameLogViewModel,
    /** The page's details, which say whether the line should keep its place while they are on their way. */
    val details: StateFlow<GameDetailsState>,
) {
    /** The line under the game's buttons, which gets the focus back when the editor closes. */
    val lineFocus = FocusRequester()
}

/** Connects a game's page to the player's log through the page's view model. */
@Composable
internal fun rememberGameLogController(details: GameDetailsViewModel): GameLogController {
    val model: GameLogViewModel = koinViewModel(key = "game-log", parameters = { parametersOf(details.logGames()) })
    return remember(model, details) { GameLogController(model, details.gameDetailsState) }
}

// Null while the page loads or switches, so that a log never takes one release's platforms for another's.
private fun GameDetailsViewModel.logGames(): StateFlow<LogGame?> =
    gameDetailsState
        .map { state ->
            (state as? GameDetailsState.Success)?.takeUnless { it.isSwitchingVersion }?.gameDetails?.toLogGame()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
