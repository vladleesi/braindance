// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.config.LocalAppEndpoints
import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.ui.components.LocalShareSheet
import dev.vladleesi.braindanceapp.ui.components.ShareSheet
import dev.vladleesi.braindanceapp.ui.library.ProcessDeath
import dev.vladleesi.braindanceapp.ui.library.ScreenHarness
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A game's page while its details load: what a card told shows at once and stays where it is when the rest arrives. */
@OptIn(ExperimentalTestApi::class)
class GameLoadingTest {
    private var state: GameDetailsState by mutableStateOf(GameDetailsState.Loading())
    private val sharing =
        object : ShareSheet {
            override fun isSupported(): Boolean = true

            override fun share(text: String) = Unit
        }

    private val known =
        GameDetails(
            id = 7,
            name = NAME,
            summary = "",
            storyline = "",
            coverImageUrl = "",
            backdrop = null,
            expectsBackdrop = true,
            releaseDate = null,
            platforms = emptyList(),
            stores = emptyList(),
            genres = emptyList(),
        )
    private val loaded =
        known.copy(
            summary = "A remote valley.",
            backdrop = BackdropImage("https://x.test/1", "https://x.test/2", "https://x.test/3", "https://x.test/4"),
            expectsBackdrop = false,
            releaseDate = "Oct 29, 2026",
            developer = "Sample Studio",
            platformNames = listOf("PC"),
        )

    private fun ComposeUiTest.showPage(
        width: Int,
        height: Int,
    ) = with(ScreenHarness()) { show { Page(width, height) } }

    @Composable
    private fun Page(
        width: Int,
        height: Int,
    ) {
        val density = LocalDensity.current
        val window =
            object : WindowInfo {
                override val isWindowFocused = true
                override val containerSize = with(density) { IntSize(width.dp.roundToPx(), height.dp.roundToPx()) }
            }
        CompositionLocalProvider(
            LocalWindowInfo provides window,
            LocalAppEndpoints provides AppEndpoints("https://api.test", "https://app.test", "", staging = false),
            LocalShareSheet provides sharing,
        ) {
            Box(Modifier.size(width.dp, height.dp)) {
                GameDetailsContent(
                    state = state,
                    recommendations = RecommendationsState.Unavailable,
                    modifier = Modifier,
                    onBack = {},
                    onRetry = { state = GameDetailsState.Loading(known) },
                    onOpenGame = {},
                    onSelectVersion = {},
                    libraryActions = { _, _ -> Text(BUTTONS) },
                )
            }
        }
    }

    /** The hero's title. The top bar over it repeats the name, unseen until the page scrolls. */
    private fun ComposeUiTest.title() = onAllNodes(isHeading() and hasText(NAME)).onFirst()

    private fun ComposeUiTest.places(): List<DpRect> {
        waitForIdle()
        return listOf(
            title().getBoundsInRoot(),
            onNodeWithContentDescription("Image: $NAME").getBoundsInRoot(),
            onNodeWithText(BUTTONS).getBoundsInRoot(),
        )
    }

    @Test
    fun theCoverTheTitleAndTheButtonsStayWhereTheyAreWhenTheDetailsArrive() = staysInPlace(width = 390, height = 800)

    @Test
    fun theSameHoldsOnATablet() = staysInPlace(width = 1000, height = 800)

    private fun staysInPlace(
        width: Int,
        height: Int,
    ) = runComposeUiTest {
        state = GameDetailsState.Loading(known)
        showPage(width, height)
        onNodeWithContentDescription(LOADING).assertExists()
        val before = places()
        state = GameDetailsState.Success(loaded)
        assertEquals(before, places())
        onNodeWithContentDescription(LOADING).assertDoesNotExist()
        onNodeWithText("A remote valley.").assertExists()
    }

    @Test
    fun onAPhoneTheGenreTagsHaveTheirPlaceUnderThePlatforms() =
        runComposeUiTest {
            var waiting by mutableStateOf(true)
            val tagged = loaded.copy(platformNames = listOf(LONG_PLATFORMS), genres = listOf(GenreTag(1, "Shooter")))
            with(ScreenHarness()) {
                show {
                    Box(Modifier.width(390.dp).testTag(HERO)) {
                        GameDetailsHero(
                            details = if (waiting) known else tagged,
                            expanded = false,
                            libraryActions = {},
                            onGenreClick = null,
                            waiting = waiting,
                        )
                    }
                }
            }
            val before = onNodeWithTag(HERO).getBoundsInRoot().height.value
            waiting = false
            waitForIdle()
            assertEquals(before, onNodeWithTag(HERO).getBoundsInRoot().height.value, absoluteTolerance = 1f)
        }

    @Test
    fun aGameKnownToHaveNoPictureOpensWithoutItsPlace() =
        runComposeUiTest {
            state = GameDetailsState.Loading(known.copy(expectsBackdrop = false))
            showPage(width = 390, height = 800)
            val before = places()
            state = GameDetailsState.Success(loaded.copy(backdrop = null))
            assertEquals(before, places())
        }

    @Test
    fun aGameNoCardHasToldAboutShowsOnlyPlacesAndNoShare() =
        runComposeUiTest {
            showPage(width = 390, height = 800)
            onNodeWithContentDescription(LOADING).assertExists()
            onNodeWithContentDescription("Back").assertIsDisplayed()
            onNodeWithContentDescription("Share", substring = true).assertDoesNotExist()
            onNodeWithText(BUTTONS).assertDoesNotExist()
            state = GameDetailsState.Success(loaded)
            waitForIdle()
            title().assertExists()
            onNodeWithText(BUTTONS).assertExists()
        }

    @Test
    fun aFailureKeepsTheCoverAndTheTitleAndSaysSoUnderThem() =
        runComposeUiTest {
            state = GameDetailsState.Loading(known)
            showPage(width = 390, height = 800)
            val before = places().take(2)
            state = GameDetailsState.Error(DataError.Network, known)
            assertEquals(before, places().take(2))
            onNodeWithText("Can't reach the server", substring = true).assertExists()
            onNodeWithText("Retry").assertExists()
            onNodeWithContentDescription(LOADING).assertDoesNotExist()
        }

    @Test
    fun aRestoredPageKeepsItsPlaceAndItsTabWhileTheDetailsLoadAgain() =
        runComposeUiTest {
            val page = loaded.copy(facts = longFacts, relations = GameRelations(related = tabs))
            state = GameDetailsState.Success(page)
            val harness = ScreenHarness()
            val kill = ProcessDeath()
            setContent { kill.Survives { harness.Around { Page(width = 390, height = 640) } } }
            onNodeWithText("Extra").performScrollTo()
            onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))[1].performClick()
            onNodeWithText("Remaster").performScrollTo()
            waitForIdle()
            val place = scrolled()
            assertTrue(place > 0f)

            kill.happens(this) { state = GameDetailsState.Loading(known) }
            waitForIdle()
            state = GameDetailsState.Success(page)
            waitForIdle()

            onNodeWithText("Remaster").assertExists()
            assertEquals(place, scrolled())
        }

    @Test
    fun thePageStaysWhereItWasScrolledToWhileItLoaded() =
        runComposeUiTest {
            state = GameDetailsState.Loading(known)
            showPage(width = 390, height = 400)
            onNodeWithText(BUTTONS).performTouchInput { swipeUp(startY = 0f, endY = -100.dp.toPx()) }
            waitForIdle()
            val place = scrolled()
            assertTrue(place > 0f)
            state = GameDetailsState.Success(loaded.copy(facts = longFacts))
            waitForIdle()
            assertEquals(place, scrolled())
        }

    private fun ComposeUiTest.scrolled(): Float =
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .onFirst()
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    private val longFacts = GameFactsModel(rows = List(30) { GameFact(FactLabel.Series, "Fact $it") })
    private val tabs =
        listOf(
            RelatedGroup(RelatedCategory.EXTRAS, listOf(related(id = 100, title = "Extra"))),
            RelatedGroup(RelatedCategory.OTHER_VERSIONS, listOf(related(id = 200, title = "Remaster"))),
        )

    private fun related(
        id: Int,
        title: String,
    ) = RelatedGame(id = id, title = title, kind = GameKind.DLC, year = 2020, coverUrl = "")

    private companion object {
        const val NAME = "Signal Valley"
        const val HERO = "Hero"
        const val LONG_PLATFORMS = "Xbox Series X|S, Nintendo Switch, Apple macOS"
        const val BUTTONS = "Your row"
        const val LOADING = "Loading game details"
    }
}
