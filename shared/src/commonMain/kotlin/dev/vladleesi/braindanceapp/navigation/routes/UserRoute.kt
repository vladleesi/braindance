// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation.routes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.vladleesi.braindanceapp.ui.user.UserScreen
import kotlinx.serialization.Serializable

/**
 * Someone's public profile, or one part of it, or one of their lists: the screens of `/u/{handle}`. It opens on top of
 * the current tab, so Back returns to where the player came from. Nothing of another person's profile is saved with
 * the route or on the device: only this address is, and the page reads the profile again when it opens.
 */
@Serializable
data class UserRoute(
    val handle: String,
    val section: UserSection = UserSection.Overview,
    val listId: String? = null,
) : Route {
    @Composable
    override fun Content(
        modifier: Modifier,
        paddingValues: PaddingValues,
    ) {
        UserScreen(route = this, modifier = modifier.padding(paddingValues))
    }
}
