// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a screen reader and a keyboard meet on the Library (C3-7): roles, names, sizes, and that each control acts. */
@OptIn(ExperimentalTestApi::class)
class LibraryScreenSemanticsTest {
    private val entries =
        listOf(
            game(1, "Zelda", LibraryStatus.Playing),
            game(2, "Hades", LibraryStatus.Completed),
        )

    private fun SemanticsNodeInteraction.hasRole(role: Role) =
        assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, role))

    private fun ComposeUiTest.screen(
        fake: FakeLibraryRepository =
            fakeLibrary(summary(playing = 1, completed = 1, wishlist = 3), entries),
    ): FakeLibraryRepository {
        with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
        waitForIdle()
        return fake
    }

    @Test
    fun tabsAreTabsWithTheirCountInTheirName() =
        runComposeUiTest {
            screen()
            onNodeWithContentDescription("Collection, 2").hasRole(Role.Tab).assertIsSelected()
            onNodeWithContentDescription("Wishlist, 3").hasRole(Role.Tab)
            onNodeWithContentDescription("Lists, 0").hasRole(Role.Tab)
        }

    @Test
    fun chipsAreRadioButtonsAndTheSelectedOneIsChecked() =
        runComposeUiTest {
            screen()
            onNodeWithContentDescription("All games, 2").hasRole(Role.RadioButton).assertIsSelected()
            onNodeWithContentDescription("Playing, 1").hasRole(Role.RadioButton)
            onNodeWithContentDescription("Dropped, 0").hasRole(Role.RadioButton)
        }

    @Test
    fun theSortMenuOffersRadioItemsAndPickingOneReachesTheViewModel() =
        runComposeUiTest {
            val fake = screen()
            onNodeWithContentDescription("Sort by, Recently added").performClick()
            waitForIdle()
            onNodeWithText("Recently added", useUnmergedTree = true)
            onNode(
                hasText("Name") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
            ).assertExists()
            onNode(
                hasText("Name") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
            ).performClick()
            waitUntil(timeoutMillis = 3_000) { fake.shelfRequests.any { it.sort == LibrarySort.Name } }
        }

    /** Owner batch 2026-12-20, item 2: the sort is the design's "Sort by" sheet on Android and iOS, not a dropdown. */
    @Test
    fun theSortIsTheDesignsSortBySheetWithCloseAndTheCurrentSortChecked() =
        runComposeUiTest {
            val fake = screen()
            onNodeWithContentDescription("Sort by, Recently added").performClick()
            waitForIdle()
            onNode(hasText("Sort by") and isHeading()).assertExists()
            val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
            onNode(hasText("Recently added") and radio).assertIsSelected()
            onNode(hasText("Name") and radio).assertExists()
            onNode(hasText("Release date") and radio).assertExists()
            val close = onNodeWithContentDescription("Close").fetchSemanticsNode()
            assertTrue(close.size.width >= 44 * density.density, "Close is a finger's 44 dp: ${close.size}")
            onNodeWithContentDescription("Close").performClick()
            waitUntil(
                timeoutMillis = 3_000,
            ) { onAllNodes(hasText("Sort by") and isHeading()).fetchSemanticsNodes().isEmpty() }

            onNodeWithContentDescription("Sort by, Recently added").performClick()
            waitForIdle()
            onNode(hasText("Release date") and radio).performClick()
            waitUntil(timeoutMillis = 3_000) { fake.shelfRequests.any { it.sort == LibrarySort.Release } }
            waitUntil(
                timeoutMillis = 3_000,
            ) { onAllNodes(hasText("Sort by") and isHeading()).fetchSemanticsNodes().isEmpty() }
            onNodeWithContentDescription("Sort by, Release date").assertExists()
        }

    @Test
    fun theSearchFieldHasALabelAndAClearButtonAndReachesTheViewModel() =
        runComposeUiTest {
            val fake = screen()
            onNodeWithText("Search by name").assertExists()
            onNode(hasContentDescription("Search this page")).performTextInput("zel")
            onNodeWithContentDescription("Clear search").assertExists()
            waitUntil(timeoutMillis = 3_000) { fake.shelfRequests.any { it.query == "zel" } }
            onNodeWithContentDescription("Clear search").performClick()
            waitUntil(timeoutMillis = 3_000) { fake.shelfRequests.last().query == null }
        }

    @Test
    fun aCardIsOneButtonThatOpensThePickerByLongPressAndByAScreenReaderAction() =
        runComposeUiTest {
            screen()
            val card = onNodeWithContentDescription("Zelda, Playing")
            card.hasRole(Role.Button)
            card.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
            val action =
                card
                    .fetchSemanticsNode()
                    .config[SemanticsActions.CustomActions]
                    .single { it.label == "Change status or lists for Zelda" }
            // No badge over the cover: the action is the card's own, and nothing else is named for it.
            val badge = hasContentDescription("Change status or lists for Zelda") and hasClickAction()
            assertEquals(0, onAllNodes(badge).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasContentDescription("Search games")).fetchSemanticsNodes().size)
            onNodeWithContentDescription("New list").assertExists()
            assertTrue(runOnIdle { action.action() })
            waitForIdle()
            onNodeWithText("Pick one").assertExists()
        }

    @Test
    fun aLongPressOnACardOpensThePickerForThatGame() =
        runComposeUiTest {
            screen()
            onNodeWithContentDescription("Zelda, Playing").performTouchInput { longClick() }
            waitForIdle()
            onNodeWithText("Pick one").assertExists()
            onNodeWithText("Any number").assertExists()
        }

    @Test
    fun aTapOnACardStillOpensTheGameAndNotThePicker() =
        runComposeUiTest {
            screen()
            onNodeWithContentDescription("Zelda, Playing").performClick()
            waitForIdle()
            assertEquals(0, onAllNodes(hasText("Pick one")).fetchSemanticsNodes().size)
        }

    @Test
    fun theTitleIsAHeading() =
        runComposeUiTest {
            screen()
            onNode(hasText("Library") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertExists()
        }

    @Test
    fun everyControlIsAtLeast44Dp() =
        runComposeUiTest {
            screen()
            val names =
                listOf(
                    "Collection, 2",
                    "Wishlist, 3",
                    "All games, 2",
                    "Playing, 1",
                    "Sort by, Recently added",
                    "New list",
                )
            for (name in names) {
                // The icon buttons carry their name on the icon inside a larger touch target, so the target is the
                // node that clicks, which is the name's own node or the one around it.
                val target =
                    hasClickAction() and (hasContentDescription(name) or hasAnyDescendant(hasContentDescription(name)))
                val node = onAllNodes(target).fetchSemanticsNodes().maxBy { it.size.width * it.size.height }
                val widthDp = node.size.width / density.density
                val heightDp = node.size.height / density.density
                assertTrue(widthDp >= 43.5f && heightDp >= 43.5f, "$name is $widthDp by $heightDp dp")
            }
        }

    @Test
    fun tabAndChipSelectionReachTheViewModelsSections() =
        runComposeUiTest {
            val fake = screen()
            onNodeWithContentDescription("Playing, 1").performClick()
            waitUntil(timeoutMillis = 3_000) { fake.shelfRequests.any { it.status == LibraryStatus.Playing } }
            onNodeWithContentDescription("Wishlist, 3").performClick()
            waitUntil(timeoutMillis = 3_000) { fake.shelfRequests.any { it.wishlist } }
            assertEquals(true, fake.shelfRequests.last().wishlist)
        }
}
