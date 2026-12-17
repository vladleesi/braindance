// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.persistence.library.LibraryGameHints
import dev.vladleesi.braindanceapp.ui.components.details.GameLibraryActions
import dev.vladleesi.braindanceapp.ui.components.details.GameLibraryCommands
import dev.vladleesi.braindanceapp.ui.components.details.libraryHintFor
import dev.vladleesi.braindanceapp.ui.components.library.CollectionPicker
import dev.vladleesi.braindanceapp.ui.components.library.PickerTarget
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetails
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetailsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameLibraryState
import dev.vladleesi.braindanceapp.ui.viewmodels.GameLibraryViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** What a game's page needs of the library: the hero's buttons, and the picker they open. */
@Stable
internal class GameLibraryParts(
    val actions: @Composable (details: GameDetails, switching: Boolean, fillWidth: Boolean) -> Unit,
    val picker: @Composable () -> Unit,
)

/**
 * Connects a game's page to the library through the page's view model: the buttons for the game it shows now, the
 * picker they open, and the facts the library may remember about the game. The page's own view model owns what the
 * game is, so the buttons never follow another one.
 */
@Composable
internal fun rememberGameLibrary(details: GameDetailsViewModel): GameLibraryParts {
    val libraryModel: GameLibraryViewModel =
        koinViewModel(key = "game-library", parameters = { parametersOf(details.shownGameId) })
    val pickerModel: CollectionPickerViewModel = koinViewModel(key = "game-picker")
    return rememberGameLibrary(
        details = details,
        libraryModel = libraryModel,
        pickerModel = pickerModel,
        repository = koinInject<LibraryRepository>(),
        hints = koinInject<LibraryGameHints>(),
    )
}

@Composable
internal fun rememberGameLibrary(
    details: GameDetailsViewModel,
    libraryModel: GameLibraryViewModel,
    pickerModel: CollectionPickerViewModel,
    repository: LibraryRepository,
    hints: LibraryGameHints,
): GameLibraryParts {
    val navigator = LocalNavigator.current
    val libraryState by libraryModel.state.collectAsStateWithLifecycle()
    val shownGameId by details.shownGameId.collectAsStateWithLifecycle()
    val pageState by details.gameDetailsState.collectAsStateWithLifecycle()
    var target by remember { mutableStateOf<PickerTarget?>(null) }
    val primaryFocus = remember { FocusRequester() }
    LaunchedEffect(libraryModel) { libraryModel.load() }
    val hint = remember(pageState, shownGameId) { libraryHintFor(pageState, shownGameId) }
    LaunchedEffect(hint) { hint?.let { hints.remember(it.gameId, it.facts) } }
    return GameLibraryParts(
        actions = { shown, switching, fillWidth ->
            GameLibraryActions(
                state = libraryState,
                switching = switching,
                fillWidth = fillWidth,
                commands =
                    GameLibraryCommands(
                        openPicker = {
                            target =
                                PickerTarget(
                                    gameId = shownGameId,
                                    title = shown.name,
                                    coverUrl = shown.coverImageUrl.takeIf { it.isNotBlank() && !shown.isAdult },
                                    adult = shown.isAdult,
                                    expected = libraryState.toStanding(),
                                    opener = primaryFocus,
                                )
                        },
                        toggleWishlist = libraryModel::toggleWishlist,
                        signIn = { navigator.navigate(SignInRoute) },
                        retry = libraryModel::retry,
                    ),
                primaryFocus = primaryFocus,
            )
        },
        picker = {
            CollectionPicker(
                target = target,
                viewModel = pickerModel,
                repository = repository,
                onClose = { target = null },
            )
        },
    )
}

private fun GameLibraryState.toStanding(): GameStanding? =
    when (this) {
        GameLibraryState.NotInLibrary -> GameStanding.NotInLibrary
        GameLibraryState.OnWishlist -> GameStanding.OnWishlist
        is GameLibraryState.InCollection -> GameStanding.InCollection(status)
        else -> null
    }
