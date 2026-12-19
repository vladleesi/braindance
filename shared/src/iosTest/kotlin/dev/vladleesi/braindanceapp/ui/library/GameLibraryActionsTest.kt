// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.ui.components.details.GameLibraryActions
import dev.vladleesi.braindanceapp.ui.components.details.GameLibraryCommands
import dev.vladleesi.braindanceapp.ui.components.details.OnYourLists
import dev.vladleesi.braindanceapp.ui.viewmodels.GameLibraryState
import dev.vladleesi.braindanceapp.ui.viewmodels.GameOnList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The hero's library buttons (C3-13): each state of the library, and what each button does. */
@OptIn(ExperimentalTestApi::class)
class GameLibraryActionsTest {
    private val events = mutableListOf<String>()
    private val commands =
        GameLibraryCommands(
            openPicker = { events += "picker" },
            toggleWishlist = { events += "wishlist" },
            signIn = { events += "signIn" },
            retry = { events += "retry" },
        )

    private fun ComposeUiTest.actions(
        state: GameLibraryState,
        switching: Boolean = false,
        fillWidth: Boolean = true,
        focus: FocusRequester = FocusRequester(),
    ) {
        with(ScreenHarness()) {
            show {
                Box(
                    Modifier.size(360.dp, 200.dp),
                ) { GameLibraryActions(state, switching, fillWidth, commands, focus) }
            }
        }
        waitForIdle()
    }

    @Test
    fun aGameNotInTheLibraryOffersTheCollectionPickerAndATogglingHeart() =
        runComposeUiTest {
            actions(GameLibraryState.NotInLibrary)
            onNodeWithText("Add to collection").performClick()
            val heart = onNodeWithContentDescription("Add to wishlist")
            heart.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            heart.assertIsOff().performClick()
            assertEquals(listOf("picker", "wishlist"), events)
        }

    @Test
    fun aWishlistedGameShowsThePressedHeart() =
        runComposeUiTest {
            actions(GameLibraryState.OnWishlist)
            onNodeWithContentDescription("On wishlist")
                .assertIsOn()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        }

    @Test
    fun aGameInTheCollectionShowsItsStatusInsteadOfTheHeart() =
        runComposeUiTest {
            actions(GameLibraryState.InCollection(LibraryStatus.Playing))
            onNodeWithContentDescription("Playing. Change status or lists").performClick()
            assertEquals(listOf("picker"), events)
            assertEquals(0, onAllNodes(hasContentDescription("Add to wishlist")).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasContentDescription("On wishlist")).fetchSemanticsNodes().size)
        }

    @Test
    fun theStatusButtonHasOneLabelAndDoesNotReadItsTextAfterIt() =
        runComposeUiTest {
            actions(GameLibraryState.InCollection(LibraryStatus.Playing))
            val button = onNodeWithContentDescription("Playing. Change status or lists")
            val config = button.fetchSemanticsNode().config
            // The label stands for the visible text, so a screen reader reads it once: "Playing. Change status or
            // lists" and not "Playing. Change status or lists, Playing".
            assertEquals(listOf("Playing. Change status or lists"), config[SemanticsProperties.ContentDescription])
            assertTrue(SemanticsProperties.Text !in config, "the visible text is not read after the label")
            button.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }

    @Test
    fun aGameInTheCollectionWithAnUnknownStatusSaysAddToCollection() =
        runComposeUiTest {
            actions(GameLibraryState.InCollection(null))
            onNodeWithText("Add to collection").performClick()
            assertEquals(listOf("picker"), events)
        }

    @Test
    fun aGuestsButtonsLeadToSignInAndTheHeartIsAPlainButton() =
        runComposeUiTest {
            actions(GameLibraryState.SignedOut)
            onNodeWithText("Add to collection").performClick()
            val heart = onNodeWithContentDescription("Add to wishlist")
            heart.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ToggleableState))
            heart.performClick()
            assertEquals(listOf("signIn", "signIn"), events)
        }

    @Test
    fun aFailureOffersTryAgain() =
        runComposeUiTest {
            actions(GameLibraryState.Failed)
            onNodeWithText("Your library could not be loaded. Try again").performClick()
            assertEquals(listOf("retry"), events)
        }

    @Test
    fun whileTheStateIsUnknownOrAVersionSwitchesThereIsOnlyAPlaceholderWithNothingToPress() =
        runComposeUiTest {
            actions(GameLibraryState.NotInLibrary, switching = true)
            assertEquals(0, onAllNodes(hasText("Add to collection")).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasContentDescription("Add to wishlist")).fetchSemanticsNodes().size)
        }

    @Test
    fun aWideLayoutLabelsTheWishlistButtonAndKeepsItToggling() =
        runComposeUiTest {
            actions(GameLibraryState.OnWishlist, fillWidth = false)
            onNodeWithText("On wishlist").assertIsOn().performClick()
            assertEquals(listOf("wishlist"), events)
        }

    @Test
    fun theSameFocusRequesterServesTheMainButtonWhicheverStateItIsIn() =
        runComposeUiTest {
            val focus = FocusRequester()
            var state by mutableStateOf<GameLibraryState>(GameLibraryState.NotInLibrary)
            with(ScreenHarness()) {
                show { Box(Modifier.size(360.dp, 200.dp)) { GameLibraryActions(state, false, true, commands, focus) } }
            }
            waitForIdle()
            state = GameLibraryState.InCollection(LibraryStatus.Playing)
            waitForIdle()
            focus.requestFocus()
            waitForIdle()
            onNodeWithContentDescription("Playing. Change status or lists").assertIsFocused()
        }

    @Test
    fun thePlaceholderKeepsTheHeightOfTheButtons() =
        runComposeUiTest {
            var state by mutableStateOf<GameLibraryState>(GameLibraryState.Unknown)
            with(ScreenHarness()) {
                show {
                    Box(Modifier.size(360.dp, 200.dp)) {
                        GameLibraryActions(
                            state,
                            false,
                            true,
                            commands,
                            remember { FocusRequester() },
                            Modifier.testTag("actions"),
                        )
                    }
                }
            }
            waitForIdle()
            assertTrue(onAllNodes(hasText("Add to collection")).fetchSemanticsNodes().isEmpty())
            val placeholder = onNodeWithTag("actions").fetchSemanticsNode().size.height
            state = GameLibraryState.NotInLibrary
            waitForIdle()
            val buttons = onNodeWithTag("actions").fetchSemanticsNode().size.height
            assertEquals(buttons, placeholder, "nothing moves when the buttons arrive")
        }

    private fun ComposeUiTest.onLists(lists: List<GameOnList>) {
        with(ScreenHarness()) {
            show {
                Box(Modifier.size(360.dp, 200.dp)) {
                    OnYourLists(lists, onOpenList = { events += "list $it" }, onShowAll = { events += "all" })
                }
            }
        }
        waitForIdle()
    }

    @Test
    fun theListsAGameIsOnAreNamedAsLinksAndTheRestPastTwoAreCounted() =
        runComposeUiTest {
            val lists =
                listOf("Co-op nights", "Favorites", "Soulslikes", "Short").mapIndexed { index, name ->
                    GameOnList("l$index", name)
                }
            onLists(lists)
            val line = onNodeWithText("On your lists: Co-op nights, Favorites and 2 more")
            line.performFirstLinkClick { (it.item as LinkAnnotation.Clickable).tag == "l1" }
            line.performFirstLinkClick { (it.item as LinkAnnotation.Clickable).tag == "more" }
            assertEquals(listOf("list l1", "all"), events)
        }

    @Test
    fun twoListsAreBothNamedWithNothingCounted() =
        runComposeUiTest {
            onLists(listOf(GameOnList("a", "Co-op nights"), GameOnList("b", "Favorites")))
            onNodeWithText("On your lists: Co-op nights, Favorites").assertExists()
        }
}
