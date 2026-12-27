// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import dev.vladleesi.braindanceapp.system.LibraryViewMode

/**
 * A game on a Library page in the chosen [mode]: a [LibraryGameCard] with [cardLabel] under its title, or a
 * [LibraryGameRow] whose line says what [rowLead] gives and when the game was added. [showRelease] puts the release
 * first, as the wishlist does, and [onList] says where a game stands outside the collection, as a list page does.
 */
@Composable
@Suppress("LongParameterList")
internal fun LibraryGameEntry(
    mode: LibraryViewMode,
    item: LibraryItem,
    cardLabel: String?,
    showRelease: Boolean,
    onList: Boolean,
    onOpen: (gameId: Long) -> Unit,
    onQuickAction: () -> Unit,
    quickActionFocus: FocusRequester,
) {
    when (mode) {
        LibraryViewMode.Grid ->
            LibraryGameCard(
                item = item,
                subLabel = cardLabel,
                onOpen = onOpen,
                onQuickAction = onQuickAction,
                quickActionFocus = quickActionFocus,
            )
        LibraryViewMode.List ->
            LibraryGameRow(
                item = item,
                lead = item.rowLead(showRelease = showRelease, onList = onList),
                onOpen = onOpen,
                onQuickAction = onQuickAction,
                quickActionFocus = quickActionFocus,
            )
    }
}
