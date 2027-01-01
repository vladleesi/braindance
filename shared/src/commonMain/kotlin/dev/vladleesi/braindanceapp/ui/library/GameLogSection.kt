// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.ui.game.GameDetailsState
import dev.vladleesi.braindanceapp.ui.game.rememberDelayedLoading

/**
 * The line of the player's log in the game's row, for a game in the collection. While the page's details, or another
 * release's, are on their way there is no line, and a [collected] game's keeps its place. A page whose details failed
 * has neither.
 */
@Composable
internal fun GameLogSection(
    controller: GameLogController,
    collected: Boolean,
) {
    val line by controller.model.line.collectAsStateWithLifecycle()
    val details by controller.details.collectAsStateWithLifecycle()
    val expected = collected && details.isAwaitingDetails()
    val shimmer = rememberDelayedLoading(expected)
    val shown = line
    if (shown != null) {
        GameLogFocusRing {
            GameLogLine(
                line = shown,
                onClick = controller.model::open,
                modifier = Modifier.focusRequester(controller.lineFocus),
            )
        }
    } else if (expected) {
        GameLogLinePlace(shimmer)
    }
}

private fun GameDetailsState.isAwaitingDetails() =
    this is GameDetailsState.Loading || (this is GameDetailsState.Success && isSwitchingVersion)

/** The room of the line while the page does not know the game yet, for one the library says is in the collection. */
@Composable
internal fun GameLogPlace(
    library: GameLibraryController,
    shimmer: Boolean,
) {
    val state by library.libraryModel.state.collectAsStateWithLifecycle()
    if (state is GameLibraryState.InCollection) GameLogLinePlace(shimmer)
}
