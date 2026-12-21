// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.repository.LibraryPage
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.system.platformTouchTarget
import dev.vladleesi.braindanceapp.ui.components.library.LibraryViewToggle
import dev.vladleesi.braindanceapp.ui.screens.LibraryListScreen
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Criterion 24: the View choice, Grid and List, ends the count and sort line on every page that has games. */
@OptIn(ExperimentalTestApi::class)
class LibraryViewToggleTest {
    private val entries =
        listOf(
            game(1, "Zelda", LibraryStatus.Playing),
            game(2, "Hades", LibraryStatus.Completed),
            game(3, "Celeste", LibraryStatus.Wishlist),
        )
    private val listId = "4b1f3a2e-0c5d-4e6f-8a7b-000000000001"

    private fun fake(): FakeLibraryRepository =
        fakeLibrary(
            summary(playing = 1, completed = 1, wishlist = 1, lists = listOf(list(listId, "Co-op nights", games = 1))),
            entries,
        )

    private fun SemanticsNodeInteraction.hasRole(role: Role) =
        assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, role))

    private fun ComposeUiTest.library(harness: ScreenHarness = ScreenHarness()): FakeLibraryRepository {
        val library = fake()
        showLibrary(harness, utcParts(library))
        return library
    }

    private fun ComposeUiTest.assertToolbarEndsWithTheChoice() {
        onNode(hasContentDescription("View")).assertExists()
        onNodeWithContentDescription("Grid").hasRole(Role.RadioButton)
        onNodeWithContentDescription("List").hasRole(Role.RadioButton)
        val sort = onNodeWithContentDescription("Sort by", substring = true).fetchSemanticsNode().boundsInRoot
        val grid = onNodeWithContentDescription("Grid").fetchSemanticsNode().boundsInRoot
        val list = onNodeWithContentDescription("List").fetchSemanticsNode().boundsInRoot
        val search = onNodeWithText("Search by name").fetchSemanticsNode().boundsInRoot
        assertTrue(sort.right <= grid.left + 1f, "the choice follows the sort: $sort then $grid")
        assertTrue(grid.right <= list.left + 1f, "grid then list: $grid then $list")
        assertTrue(list.bottom <= search.top + 1f, "the choice is on the count and sort line, above the search")
        val centerOfSort = (sort.top + sort.bottom) / 2
        assertTrue(centerOfSort in grid.top..grid.bottom, "one line: sort at $centerOfSort, choice at $grid")
        val columnRight = frameBounds().right - 16 * density.density
        assertTrue(
            abs(list.right - columnRight) <= 3 * density.density,
            "the choice ends the line: $list, to $columnRight",
        )
    }

    @Test
    fun theChoiceEndsTheLineOnAllGames() =
        runComposeUiTest {
            library()
            assertToolbarEndsWithTheChoice()
        }

    @Test
    fun theChoiceIsThereOnAStatusShelf() =
        runComposeUiTest {
            library()
            onNodeWithContentDescription("Playing, 1").performClick()
            waitForIdle()
            assertToolbarEndsWithTheChoice()
        }

    @Test
    fun theChoiceIsThereOnTheWishlist() =
        runComposeUiTest {
            library()
            onNodeWithContentDescription("Wishlist, 1").performClick()
            waitForIdle()
            assertToolbarEndsWithTheChoice()
        }

    @Test
    fun theChoiceIsThereOnAListPage() =
        runComposeUiTest {
            val library = fake()
            showPage(ScreenHarness()) { LibraryListScreen(LibraryListRoute(listId), Modifier, utcParts(library)) }
            assertToolbarEndsWithTheChoice()
        }

    @Test
    fun theListsOverviewHasNoChoice() =
        runComposeUiTest {
            library()
            onNodeWithContentDescription("Lists, 1").performClick()
            waitForIdle()
            assertEquals(0, onAllNodes(hasContentDescription("View")).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasContentDescription("Grid")).fetchSemanticsNodes().size)
        }

    @Test
    fun theChosenSideIsSelectedAndAPressChoosesTheOther() =
        runComposeUiTest {
            val harness = ScreenHarness()
            library(harness)
            onNodeWithContentDescription("Grid").assertIsSelected()
            onNodeWithContentDescription("List").assertIsNotSelected()
            onNodeWithContentDescription("List").performClick()
            waitForIdle()
            onNodeWithContentDescription("List").assertIsSelected()
            onNodeWithContentDescription("Grid").assertIsNotSelected()
            assertEquals(listOf(LibraryViewMode.List), harness.savedViews)
            onNodeWithContentDescription("Grid").performClick()
            waitForIdle()
            assertEquals(listOf(LibraryViewMode.List, LibraryViewMode.Grid), harness.savedViews)
        }

    @Test
    fun aPressOnTheSideAlreadyChosenSavesNothing() =
        runComposeUiTest {
            val harness = ScreenHarness()
            library(harness)
            onNodeWithContentDescription("Grid").performClick()
            waitForIdle()
            assertEquals(emptyList(), harness.savedViews)
        }

    @Test
    fun eachSideIsASquareOfThePlatformsTouchTarget() =
        runComposeUiTest {
            library()
            assertEquals(44.dp, platformTouchTarget, "iOS asks for 44 pt")
            for (name in listOf("Grid", "List")) {
                val node = onNodeWithContentDescription(name).fetchSemanticsNode()
                val widthDp = node.size.width / density.density
                val heightDp = node.size.height / density.density
                assertEquals(platformTouchTarget.value, widthDp, 0.5f, "$name is $widthDp by $heightDp dp")
                assertEquals(platformTouchTarget.value, heightDp, 0.5f, "$name is $widthDp by $heightDp dp")
            }
        }

    /**
     * Owner request 2026-12-20: the selector as the board draws it in the light theme. An 80 by 42 pill in the control
     * colour holds two 36 dp circles 2 apart and 3 in from its ends, the chosen one in the inverse colour.
     */
    @Test
    fun theLightThemeDrawsTheBoardsPillAndCircles() =
        runComposeUiTest {
            setContent {
                BraindanceTheme(darkTheme = false) { LibraryViewToggle(LibraryViewMode.Grid, onChoose = {}) }
            }
            waitForIdle()
            val image = onNodeWithContentDescription("View").captureToImage().toPixelMap()
            val scale = density.density
            val middleX = image.width / 2f
            val middleY = image.height / 2f

            fun at(
                xDp: Float,
                yDp: Float = 0f,
            ): Color = image[(middleX + xDp * scale).toInt(), (middleY + yDp * scale).toInt()]
            val track = Color(0xFFE8EBF1)
            val ink = Color(0xFF0A0D14)
            // From the pill's centre: the gap at 0, the circles' centres at 19, their inner edges at 1, the pill's
            // padding between 37 and 40.
            assertColor(track, at(0f), "the 2 dp gap shows the pill")
            // 13 dp under a circle's centre is past its 16 dp icon and inside its 18 dp radius.
            assertColor(ink, at(-19f, 13f), "the chosen Grid circle is filled")
            assertColor(track, at(19f, 13f), "the List circle is not")
            assertColor(track, at(-38.5f), "3 dp of pill outside the Grid circle")
            assertColor(track, at(38.5f), "3 dp of pill outside the List circle")
            assertTrue(at(41f).alpha < 0.1f, "nothing is drawn past the pill's 80 dp: ${at(41f)}")
        }

    private fun assertColor(
        expected: Color,
        actual: Color,
        what: String,
    ) {
        val close =
            abs(expected.red - actual.red) < 0.03f &&
                abs(expected.green - actual.green) < 0.03f &&
                abs(expected.blue - actual.blue) < 0.03f &&
                abs(expected.alpha - actual.alpha) < 0.03f
        assertTrue(close, "$what: expected $expected, was $actual")
    }

    @Test
    fun theTwoChoicesAreOneGroupNamedView() =
        runComposeUiTest {
            library()
            onNode(
                hasContentDescription("View"),
            ).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
        }

    @Test
    fun theSortControlShowsOnlyItsValueAndKeepsSortInItsName() =
        runComposeUiTest {
            library()
            assertEquals(0, onAllNodes(hasText("Sort"), useUnmergedTree = true).fetchSemanticsNodes().size, "no word")
            onNodeWithText("Recently added", useUnmergedTree = true).assertExists()
            val control = onNodeWithContentDescription("Sort by, Recently added")
            control.hasRole(Role.Button)
        }

    @Test
    fun countSortAndViewShareOneLineOn360DpWithTheLongestValue() =
        runComposeUiTest {
            val library = fakeLibrary(summary(playing = 1234), entries)
            library.shelfPage = { LibraryRead.Value(LibraryPage(entries, 1234, null)) }
            showLibrary(ScreenHarness(), utcParts(library), PageFrame(width = 360.dp))
            val count = onNodeWithText("1,234 games", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val sort = onNodeWithContentDescription("Sort by, Recently added").fetchSemanticsNode().boundsInRoot
            val view = onNode(hasContentDescription("View")).fetchSemanticsNode().boundsInRoot
            assertTrue(count.top < view.bottom && count.bottom > view.top, "count and view share a line: $count $view")
            assertTrue(sort.top < view.bottom && sort.bottom > view.top, "sort and view share a line: $sort $view")
            assertTrue(count.right <= sort.left && sort.right <= view.left + 1f, "in that order: $count $sort $view")
            assertTrue(view.right <= frameBounds().right - 16 * density.density + 1f, "inside the page: $view")
        }

    @Test
    fun theChoiceAtTheStartIsTheOneTheDeviceKeeps() =
        runComposeUiTest {
            library(ScreenHarness(view = LibraryViewMode.List))
            onNodeWithContentDescription("List").assertIsSelected()
            onNodeWithContentDescription("Grid").assertIsNotSelected()
        }

    @Test
    fun theChoiceSurvivesSigningOutAndSigningInAgain() =
        runComposeUiTest {
            val harness = ScreenHarness(view = LibraryViewMode.List)
            val library = library(harness)
            onNodeWithContentDescription("Zelda, Playing, Added Dec 14").assertExists()
            library.endSession(AuthState.SignedOut)
            waitForIdle()
            assertEquals(
                0,
                onAllNodes(hasContentDescription("View")).fetchSemanticsNodes().size,
                "a guest has no games",
            )
            assertEquals(LibraryViewMode.List, harness.libraryView.mode, "signing out leaves the device's choice")
            assertEquals(emptyList(), harness.savedViews, "and writes nothing")
            library.signIn("ann", summary(playing = 1, completed = 1, wishlist = 1))
            waitForIdle()
            onNodeWithContentDescription("Zelda, Playing, Added Dec 14").assertExists()
            onNodeWithContentDescription("List").assertIsSelected()
        }

    @Test
    fun theListsOverviewKeepsTheGridsSpacingWhateverTheDeviceChose() =
        runComposeUiTest {
            val lists = (1..8).map { list("4b1f3a2e-0c5d-4e6f-8a7b-00000000010$it", "List number $it", games = it) }
            val library = fakeLibrary(summary(playing = 1, completed = 1, wishlist = 1, lists = lists), entries)
            showLibrary(ScreenHarness(view = LibraryViewMode.List), utcParts(library), PageFrame(height = 640.dp))
            onNodeWithContentDescription("Lists, 8").performClick()
            waitForIdle()
            repeat(6) { onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() } }
            waitForIdle()
            val caption = onNodeWithText("Lists can hold any game, in your library or not.").fetchSemanticsNode()
            // The grid pads its end by 32 dp. A list's header room under the last line would add 20.
            val below = (frameBounds().bottom - caption.boundsInRoot.bottom) / density.density
            assertEquals(32f, below, 1f, "room under the last line")
            assertEquals(0, rowRules().size, "no rows, so no rule")
        }

    @Test
    fun noRuleIsDrawnWhereThereAreNoRows() =
        runComposeUiTest {
            val library =
                fakeLibrary(summary(playing = 1, completed = 0), listOf(game(1, "Zelda", LibraryStatus.Playing)))
            showLibrary(ScreenHarness(view = LibraryViewMode.List), utcParts(library))
            onNodeWithContentDescription("Completed, 0").performClick()
            waitForIdle()
            onNodeWithText("No games marked Completed yet.").assertExists()
            assertEquals(0, rowRules().size, "the empty state has no closing rule")
        }
}
