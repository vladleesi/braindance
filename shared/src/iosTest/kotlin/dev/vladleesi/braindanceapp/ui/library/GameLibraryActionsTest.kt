// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Your row in the hero: each state of the library, and what each pill does. */
@OptIn(ExperimentalTestApi::class)
class GameLibraryActionsTest {
    private val events = mutableListOf<String>()
    private val commands =
        GameLibraryCommands(
            openStatus = { events += "status" },
            openLists = { events += "lists" },
            toggleWishlist = { events += "wishlist" },
            signIn = { events += "signIn" },
            retry = { events += "retry" },
        )

    private fun ComposeUiTest.actions(
        state: GameLibraryState,
        switching: Boolean = false,
        focus: FocusRequester = FocusRequester(),
        listsFocus: FocusRequester = FocusRequester(),
    ) {
        with(ScreenHarness()) {
            show {
                Box(Modifier.size(360.dp, 200.dp)) { GameLibraryActions(state, switching, commands, focus, listsFocus) }
            }
        }
        waitForIdle()
    }

    @Test
    fun aGameNotInTheLibraryOffersTheStatusPartTheWishlistAndTheListsPart() =
        runComposeUiTest {
            actions(GameLibraryState.NotInLibrary)
            onNodeWithContentDescription("Add to collection: choose a status").performClick()
            val heart = onNodeWithContentDescription("Add to wishlist")
            heart.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            heart.assertIsOff().performClick()
            onNodeWithText("Add to list").performClick()
            assertEquals(listOf("status", "wishlist", "lists"), events)
        }

    @Test
    fun aWishlistedGameComesOffInPlaceAndCanStillJoinTheCollection() =
        runComposeUiTest {
            actions(GameLibraryState.OnWishlist)

            val heart = onNodeWithText("On wishlist")
            heart.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            heart.assertIsOn().performClick()
            onNodeWithContentDescription("Add to collection: choose a status").performClick()

            assertEquals(listOf("wishlist", "status"), events)
            assertEquals(0, onAllNodes(hasContentDescription("Add to wishlist")).fetchSemanticsNodes().size)
            onNodeWithText("Add to list").assertExists()
        }

    @Test
    fun aGameInTheCollectionNamesItsStatusOnTheWhitePillAndOffersNoWishlist() =
        runComposeUiTest {
            actions(GameLibraryState.InCollection(LibraryStatus.Playing))
            onNodeWithContentDescription("In your collection: Playing. Change").performClick()
            assertEquals(listOf("status"), events)
            assertEquals(0, onAllNodes(hasContentDescription("Add to wishlist")).fetchSemanticsNodes().size)
            onNodeWithText("Add to list").performClick()
            assertEquals(listOf("status", "lists"), events)
        }

    @Test
    fun theStatusPillHasOneLabelAndDoesNotReadItsTextAfterIt() =
        runComposeUiTest {
            actions(GameLibraryState.InCollection(LibraryStatus.Playing))
            val button = onNodeWithContentDescription("In your collection: Playing. Change")
            val config = button.fetchSemanticsNode().config
            // The label stands for the visible text, so a screen reader reads it once.
            assertEquals(listOf("In your collection: Playing. Change"), config[SemanticsProperties.ContentDescription])
            button.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }

    @Test
    fun aGameInTheCollectionWithAnUnknownStatusSaysAddToCollection() =
        runComposeUiTest {
            actions(GameLibraryState.InCollection(null))
            onNodeWithText("Add to collection").performClick()
            assertEquals(listOf("status"), events)
        }

    @Test
    fun aGuestsPillsAllLeadToSignInWithALineSayingSo() =
        runComposeUiTest {
            actions(GameLibraryState.SignedOut)
            onNodeWithText("Add to collection").performClick()
            val heart = onNodeWithContentDescription("Add to wishlist")
            heart.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ToggleableState))
            heart.performClick()
            onNodeWithText("Add to list").performClick()
            onNodeWithText("Signed out. Sign in to save it.").performFirstLinkClick()
            assertEquals(listOf("signIn", "signIn", "signIn", "signIn"), events)
        }

    @Test
    fun aFailureOffersTryAgain() =
        runComposeUiTest {
            actions(GameLibraryState.Failed)
            onNodeWithText("Your library could not be loaded. Try again").performClick()
            assertEquals(listOf("retry"), events)
        }

    @Test
    fun whileTheStateIsUnknownOrAVersionSwitchesThereAreOnlyPlaceholdersWithNothingToPress() =
        runComposeUiTest {
            actions(GameLibraryState.NotInLibrary, switching = true)
            assertEquals(0, onAllNodes(hasText("Add to collection")).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasContentDescription("Add to wishlist")).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasText("Add to list")).fetchSemanticsNodes().size)
        }

    @Test
    fun theWhitePillAndTheListsPillEachKeepTheirOwnFocusWhicheverStateTheRowIsIn() =
        runComposeUiTest {
            val focus = FocusRequester()
            val listsFocus = FocusRequester()
            var state by mutableStateOf<GameLibraryState>(GameLibraryState.NotInLibrary)
            with(ScreenHarness()) {
                show {
                    Box(Modifier.size(360.dp, 200.dp)) {
                        GameLibraryActions(state, false, commands, focus, listsFocus)
                    }
                }
            }
            waitForIdle()
            state = GameLibraryState.InCollection(LibraryStatus.Playing)
            waitForIdle()
            focus.requestFocus()
            waitForIdle()
            onNodeWithContentDescription("In your collection: Playing. Change").assertIsFocused()
            listsFocus.requestFocus()
            waitForIdle()
            onNodeWithText("Add to list").assertIsFocused()
        }

    @Test
    fun thePlaceholdersKeepTheHeightOfThePills() =
        runComposeUiTest {
            var state by mutableStateOf<GameLibraryState>(GameLibraryState.Unknown)
            with(ScreenHarness()) {
                show {
                    Box(Modifier.size(360.dp, 200.dp)) {
                        GameLibraryActions(
                            state,
                            false,
                            commands,
                            remember { FocusRequester() },
                            remember { FocusRequester() },
                            Modifier.testTag("actions"),
                        )
                    }
                }
            }
            waitForIdle()
            assertTrue(onAllNodes(hasText("Add to collection")).fetchSemanticsNodes().isEmpty())
            val placeholder = onNodeWithTag("actions").fetchSemanticsNode().size.height
            state = GameLibraryState.OnWishlist
            waitForIdle()
            val pills = onNodeWithTag("actions").fetchSemanticsNode().size.height
            assertEquals(pills, placeholder, "nothing moves when the pills arrive")
        }

    private fun ComposeUiTest.onLists(lists: List<GameOnList>) {
        with(ScreenHarness()) {
            show {
                Box(Modifier.size(360.dp, 200.dp)) {
                    OnYourLists(lists, onOpenList = { events += "list $it" }, resetKey = 1)
                }
            }
        }
        waitForIdle()
    }

    private val four =
        listOf(
            "Co-op nights",
            "Favorites",
            "Soulslikes",
            "Short",
        ).mapIndexed { index, name -> GameOnList("l$index", name) }

    @Test
    fun theListsAGameIsOnAreNamedAsLinksAndTheRestPastTwoAreCountedInAPill() =
        runComposeUiTest {
            onLists(four)
            val line = onNodeWithText("On your lists: Co-op nights, Favorites")
            line.performFirstLinkClick { (it.item as LinkAnnotation.Clickable).tag == "l1" }
            assertEquals(listOf("list l1"), events)
            val more = onNodeWithText("+2 more")
            more.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            assertEquals(
                "Show 2 more lists",
                more
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(SemanticsActions.OnClick)
                    ?.label,
            )
        }

    @Test
    fun thePillOpensTheRestInPlaceAndShowLessClosesThemAgain() =
        runComposeUiTest {
            onLists(four)
            onNodeWithText("+2 more").performClick()
            onNodeWithText("On your lists: Co-op nights, Favorites, Soulslikes, Short").assertExists()
            val less = onNodeWithText("Show less")
            less.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
            less.performClick()
            onNodeWithText("On your lists: Co-op nights, Favorites").assertExists()
            assertEquals(emptyList(), events, "it opens no picker")
        }

    @Test
    fun twoListsAreBothNamedWithNoPill() =
        runComposeUiTest {
            onLists(listOf(GameOnList("a", "Co-op nights"), GameOnList("b", "Favorites")))
            onNodeWithText("On your lists: Co-op nights, Favorites").assertExists()
            assertEquals(0, onAllNodes(hasText("+0 more")).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasText("Show less")).fetchSemanticsNodes().size)
        }

    @Test
    fun theListsLineStartsClosedAgainForAnotherEdition() =
        runComposeUiTest {
            var edition by mutableStateOf(1)
            with(ScreenHarness()) {
                show {
                    Box(Modifier.size(360.dp, 200.dp)) {
                        OnYourLists(four, onOpenList = {}, resetKey = edition)
                    }
                }
            }
            waitForIdle()
            onNodeWithText("+2 more").performClick()
            onNodeWithText("Show less").assertExists()
            edition = 2
            waitForIdle()
            onNodeWithText("+2 more").assertExists()
            assertEquals(0, onAllNodes(hasText("Show less")).fetchSemanticsNodes().size)
        }
}
