// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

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
import dev.vladleesi.braindanceapp.ui.components.details.GameLibraryActions
import dev.vladleesi.braindanceapp.ui.components.details.GameLibraryCommands
import dev.vladleesi.braindanceapp.ui.components.details.OnYourLists
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetails
import dev.vladleesi.braindanceapp.ui.viewmodels.GameLibraryState

/**
 * The hero's library buttons for [shown], wired to the library, with the lists the game is on under them. It reads the
 * library's state here, in its own scope, so a change of the library redraws the buttons and not the page around them.
 */
@Composable
internal fun GameLibraryButtons(
    controller: GameLibraryController,
    shown: GameDetails,
    switching: Boolean,
    fillWidth: Boolean,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalNavigator.current
    val libraryState by controller.libraryModel.state.collectAsStateWithLifecycle()
    val lists by controller.libraryModel.lists.collectAsStateWithLifecycle()
    val commands =
        remember(controller, shown, libraryState, navigator) {
            GameLibraryCommands(
                openPicker = { controller.openPicker(shown, libraryState) },
                toggleWishlist = controller.libraryModel::toggleWishlist,
                signIn = { navigator.navigate(SignInRoute) },
                retry = controller.libraryModel::retry,
            )
        }
    val showLists = lists.isNotEmpty() && !switching && libraryState != GameLibraryState.SignedOut
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        GameLibraryActions(
            state = libraryState,
            switching = switching,
            fillWidth = fillWidth,
            commands = commands,
            primaryFocus = controller.primaryFocus,
        )
        if (showLists) {
            OnYourLists(
                lists = lists,
                onOpenList = { id -> navigator.navigate(LibraryListRoute(id)) },
                onShowAll = commands.openPicker,
            )
        }
    }
}
