// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation.routes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.vladleesi.braindanceapp.ui.library.LibraryListScreen
import kotlinx.serialization.Serializable

/**
 * One of the player's own lists, by its ID. It opens on top of the current tab, so Back returns to where the player
 * came from. A list of another account, or one that was deleted, shows "List not found".
 */
@Serializable
data class LibraryListRoute(
    val listId: String,
) : Route {
    @Composable
    override fun Content(
        modifier: Modifier,
        paddingValues: PaddingValues,
    ) {
        LibraryListScreen(route = this, modifier = modifier.padding(paddingValues))
    }
}
