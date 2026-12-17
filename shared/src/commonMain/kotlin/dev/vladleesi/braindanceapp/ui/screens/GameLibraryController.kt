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
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryRepository
import dev.vladleesi.braindanceapp.persistence.library.LibraryGameHints
import dev.vladleesi.braindanceapp.ui.components.details.libraryHintFor
import dev.vladleesi.braindanceapp.ui.components.library.PickerTarget
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetails
import dev.vladleesi.braindanceapp.ui.viewmodels.GameDetailsViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.GameLibraryState
import dev.vladleesi.braindanceapp.ui.viewmodels.GameLibraryViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * What a game's page keeps of the library between recompositions: the target of the picker the buttons open, the
 * button the picker gives focus back to, and the facts the page tells the library about the game. It holds no library
 * or picker state itself. [GameLibraryButtons] and [GameLibraryPicker] each read the state they draw in their own
 * scope, so a change of the library redraws those two and never the page's body.
 */
@Stable
internal class GameLibraryController(
    private val details: GameDetailsViewModel,
    val libraryModel: GameLibraryViewModel,
    val pickerModel: CollectionPickerViewModel,
    val repository: LibraryRepository,
    private val hints: LibraryGameHints,
) {
    /** The main button's focus, so the picker can give focus back to it whichever of the two buttons opened it. */
    val primaryFocus = FocusRequester()

    /** What the picker is open for, or null when it is closed. */
    var target: PickerTarget? by mutableStateOf(null)
        private set

    fun openPicker(
        shown: GameDetails,
        state: GameLibraryState,
    ) {
        target =
            PickerTarget(
                gameId = details.shownGameId.value,
                title = shown.name,
                coverUrl = shown.coverImageUrl.takeIf { it.isNotBlank() && !shown.isAdult },
                adult = shown.isAdult,
                expected = state.toStanding(),
                opener = primaryFocus,
            )
    }

    fun closePicker() {
        target = null
    }

    /**
     * Tells the library about the game the page shows, whenever it changes. The page's own view model owns what the
     * game is, so the hints never follow another one.
     */
    suspend fun keepHintsFresh() {
        combine(details.gameDetailsState, details.shownGameId, ::libraryHintFor)
            .filterNotNull()
            .distinctUntilChanged()
            .collect { hints.remember(it.gameId, it.facts) }
    }
}

/**
 * Connects a game's page to the library through the page's view model. The same controller serves every recomposition
 * of the page.
 */
@Composable
internal fun rememberGameLibraryController(details: GameDetailsViewModel): GameLibraryController {
    val libraryModel: GameLibraryViewModel =
        koinViewModel(key = "game-library", parameters = { parametersOf(details.shownGameId) })
    val pickerModel: CollectionPickerViewModel = koinViewModel(key = "game-picker")
    return rememberGameLibraryController(
        details = details,
        libraryModel = libraryModel,
        pickerModel = pickerModel,
        repository = koinInject<LibraryRepository>(),
        hints = koinInject<LibraryGameHints>(),
    )
}

@Composable
internal fun rememberGameLibraryController(
    details: GameDetailsViewModel,
    libraryModel: GameLibraryViewModel,
    pickerModel: CollectionPickerViewModel,
    repository: LibraryRepository,
    hints: LibraryGameHints,
): GameLibraryController {
    val controller =
        remember(details, libraryModel, pickerModel, repository, hints) {
            GameLibraryController(details, libraryModel, pickerModel, repository, hints)
        }
    LaunchedEffect(controller) { controller.libraryModel.load() }
    LaunchedEffect(controller) { controller.keepHintsFresh() }
    return controller
}

private fun GameLibraryState.toStanding(): GameStanding? =
    when (this) {
        GameLibraryState.NotInLibrary -> GameStanding.NotInLibrary
        GameLibraryState.OnWishlist -> GameStanding.OnWishlist
        is GameLibraryState.InCollection -> GameStanding.InCollection(status)
        else -> null
    }
