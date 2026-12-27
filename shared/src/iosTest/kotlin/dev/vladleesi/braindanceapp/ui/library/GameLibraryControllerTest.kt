// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.games.GameDetailsRepo
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.persistence.library.LibraryGameHints
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.game.GameDetails
import dev.vladleesi.braindanceapp.ui.game.GameDetailsViewModel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What a game's page keeps of the library: one controller for as long as the page lives. */
@OptIn(ExperimentalTestApi::class)
class GameLibraryControllerTest {
    @Test
    fun theSameControllerServesEveryRecompositionOfThePage() =
        runComposeUiTest {
            val client = mockBackendClient(StandardTestDispatcher()) { respondJson("{}") }
            val details = GameDetailsViewModel(gameId = 7, gameDetailsRepo = GameDetailsRepo(GamesRemote(client)))
            val repository = FakeLibraryRepository(AuthState.SignedOut)
            val libraryModel = GameLibraryViewModel(details.shownGameId, repository)
            val pickerModel = CollectionPickerViewModel(repository)
            val seen = mutableListOf<GameLibraryController>()
            var recompositions by mutableIntStateOf(0)

            setContent {
                // Read in composition, so that a change of it recomposes this content.
                recompositions
                seen +=
                    rememberGameLibraryController(
                        details,
                        libraryModel,
                        pickerModel,
                        repository,
                        LibraryGameHints {
                            _,
                            _,
                            ->
                        },
                    )
            }
            waitForIdle()
            recompositions = 1
            waitForIdle()
            recompositions = 2
            waitForIdle()

            assertTrue(seen.size >= 3, "the page recomposed ${seen.size} times")
            seen.forEach { assertSame(seen.first(), it) }
        }

    @Test
    fun thePickerClosesWhenAnotherVersionShowsAndStaysForTheSameOne() =
        runComposeUiTest {
            val client = mockBackendClient(StandardTestDispatcher()) { respondJson("{}") }
            val details = GameDetailsViewModel(gameId = 7, gameDetailsRepo = GameDetailsRepo(GamesRemote(client)))
            val repository = FakeLibraryRepository(AuthState.SignedOut)
            val libraryModel = GameLibraryViewModel(details.shownGameId, repository)
            val pickerModel = CollectionPickerViewModel(repository)
            var controller: GameLibraryController? = null
            setContent {
                controller =
                    rememberGameLibraryController(
                        details,
                        libraryModel,
                        pickerModel,
                        repository,
                        LibraryGameHints {
                            _,
                            _,
                            ->
                        },
                    )
            }
            waitForIdle()
            val shown = checkNotNull(controller)
            val game =
                GameDetails(
                    id = 7,
                    name = "Hades",
                    summary = "",
                    storyline = "",
                    coverImageUrl = "",
                    backdrop = null,
                    releaseDate = null,
                    platforms = emptyList(),
                    stores = emptyList(),
                    genres = emptyList(),
                )
            shown.openPicker(game, GameLibraryState.NotInLibrary, PickerPart.Status)
            details.showVersion(7)
            waitForIdle()
            assertNotNull(shown.target, "the version in view is the one it was opened for")
            details.showVersion(8)
            waitForIdle()
            assertNull(shown.target, "another version closes it")
        }
}
