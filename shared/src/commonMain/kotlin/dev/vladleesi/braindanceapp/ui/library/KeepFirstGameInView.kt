// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.ui.components.CARD_CONTENT_TYPE

/** Where a switch between the grid and the rows left the first game that was in view: its place among the games. */
private class SwitchAnchor(
    var mode: LibraryViewMode,
    var gamePosition: Int? = null,
    var headerItems: Int = 0,
)

/**
 * Keeps the first game in view in view when [mode] changes. A grid and a list hold the same items, but the line the
 * page was scrolled to is a different distance down in each, and the grid only keeps its place by line: a page scrolled
 * deep would land rows away from the game being read, on a wide screen with many covers across, out of view. The game
 * is found in the layout that is leaving, before the new one is measured, and put at the top. The first game of all is
 * left where it is under its header, which stays in view. [gameIds] are the games in order, which the grid keys its
 * cards by.
 */
@Composable
internal fun KeepFirstGameInView(
    state: LazyGridState,
    mode: LibraryViewMode,
    gameIds: List<Long>,
) {
    val anchor = remember { SwitchAnchor(mode) }
    val currentIds by rememberUpdatedState(gameIds)
    SideEffect {
        if (anchor.mode == mode) return@SideEffect
        anchor.mode = mode
        val info = state.layoutInfo
        // The first game that is more than half in view: a sliver at the top edge is not the one being read.
        val first =
            info.visibleItemsInfo.firstOrNull {
                it.contentType == CARD_CONTENT_TYPE && it.offset.y + it.size.height / 2 >= info.viewportStartOffset
            }
        val position = first?.let { currentIds.indexOf(it.key) }?.takeIf { it > 0 }
        anchor.gamePosition = position
        val anchoredOnAGame = first != null && position != null
        anchor.headerItems = if (anchoredOnAGame) first.index - position else 0
    }
    LaunchedEffect(mode) {
        val position = anchor.gamePosition ?: return@LaunchedEffect
        anchor.gamePosition = null
        state.scrollToItem(anchor.headerItems + position)
    }
}
