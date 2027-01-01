// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.ui.game.GameDetails
import dev.vladleesi.braindanceapp.ui.style.Dimens

/**
 * Your row in the hero for [shown], wired to the library, with the line of the player's log and the lists the game is
 * on under it. It reads the library's state here, in its own scope, so a change of the library redraws the row and not
 * the page around it.
 */
@Composable
internal fun GameLibraryButtons(
    controller: GameLibraryController,
    shown: GameDetails,
    switching: Boolean,
    modifier: Modifier = Modifier,
    logLine: @Composable (collected: Boolean) -> Unit = {},
) {
    val navigator = LocalNavigator.current
    val libraryState by controller.libraryModel.state.collectAsStateWithLifecycle()
    val lists by controller.libraryModel.lists.collectAsStateWithLifecycle()
    val commands =
        remember(controller, shown, libraryState, navigator) {
            GameLibraryCommands(
                openStatus = { controller.openPicker(shown, libraryState, PickerPart.Status) },
                openLists = { controller.openPicker(shown, libraryState, PickerPart.Lists) },
                toggleWishlist = controller.libraryModel::toggleWishlist,
                signIn = { navigator.navigate(SignInRoute) },
                retry = controller.libraryModel::retry,
            )
        }
    val showLists = lists.isNotEmpty() && !switching && libraryState != GameLibraryState.SignedOut
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space3 - Dimens.micro)) {
        GameLibraryActions(
            state = libraryState,
            switching = switching,
            commands = commands,
            primaryFocus = controller.primaryFocus,
            listsFocus = controller.listsFocus,
        )
        logLine(libraryState is GameLibraryState.InCollection)
        if (showLists) {
            OnYourLists(
                lists = lists,
                onOpenList = { id -> navigator.navigate(LibraryListRoute(id)) },
                resetKey = shown.releaseId,
            )
        }
    }
}
