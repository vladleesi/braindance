// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Criterion 30: choosing Grid or List keeps the first game in view where it was, and reads nothing. */
@OptIn(ExperimentalTestApi::class)
class LibraryViewSwitchTest {
    private val games = (1L..40L).map { game(it, "Game ${it.toString().padStart(2, '0')}", LibraryStatus.Playing) }

    /**
     * The games a person can see, top to bottom and left to right, as "Game 07", by the start of their names. A game
     * with only a sliver on screen, at the edge of a page that has scrolled, is not one they are looking at.
     */
    private fun ComposeUiTest.gamesInView(): List<String> {
        val sliver = 40 * density.density
        return onAllNodes(hasClickAction() and hasContentDescription("Game ", substring = true))
            .fetchSemanticsNodes()
            .filter { it.boundsInRoot.height >= sliver }
            .sortedWith(compareBy({ it.boundsInRoot.top.toInt() }, { it.boundsInRoot.left }))
            .map { it.config[SemanticsProperties.ContentDescription].single().take("Game 00".length) }
    }

    private fun ComposeUiTest.scrollDown(times: Int) {
        repeat(times) { onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() } }
        waitForIdle()
    }

    private fun ComposeUiTest.screen(
        mode: LibraryViewMode,
        frame: PageFrame = PageFrame(height = 640.dp),
    ): Pair<ScreenHarness, FakeLibraryRepository> {
        val fake = fakeLibrary(summary(playing = games.size), games)
        val harness = ScreenHarness(view = mode)
        showPage(harness, frame) { LibraryScreen(Modifier, utcParts(fake)) }
        return harness to fake
    }

    /** A short swipe, which leaves the toolbar in view and takes the first line of games part of the way up. */
    private fun ComposeUiTest.scrollALittle() {
        onNode(hasScrollToIndexAction()).performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.5f) }
        waitForIdle()
    }

    @Test
    fun pressingTheChoiceWithTheToolbarPartlyScrolledAwayKeepsTheFirstGameInView() =
        runComposeUiTest {
            val (_, fake) = screen(LibraryViewMode.Grid)
            scrollALittle()
            val first = gamesInView().first()
            val reads = fake.calls.size
            onNodeWithContentDescription("List").performClick()
            waitForIdle()
            assertTrue(first in gamesInView(), "$first is still in view, now as a row: ${gamesInView()}")
            onNodeWithContentDescription("Grid").performClick()
            waitForIdle()
            assertTrue(first in gamesInView(), "and as a cover again: ${gamesInView()}")
            assertEquals(reads, fake.calls.size, "switching read nothing: ${fake.calls.drop(reads)}")
        }

    @Test
    fun aModeChangedUnderAPageScrolledDeepKeepsTheFirstGameInViewFromGridToList() =
        runComposeUiTest {
            val (harness, fake) = screen(LibraryViewMode.Grid)
            scrollDown(4)
            val first = gamesInView().first()
            assertTrue(first != "Game 01", "the page has scrolled: the first in view is $first")
            val reads = fake.calls.size
            runOnIdle { harness.libraryView.choose(LibraryViewMode.List) }
            waitForIdle()
            assertTrue(first in gamesInView(), "$first is still in view, now as a row: ${gamesInView()}")
            assertEquals(reads, fake.calls.size, "switching read nothing: ${fake.calls.drop(reads)}")
        }

    @Test
    fun aModeChangedUnderAPageScrolledDeepKeepsTheFirstGameInViewFromListToGrid() =
        runComposeUiTest {
            val (harness, fake) = screen(LibraryViewMode.List)
            scrollDown(5)
            val first = gamesInView().first()
            assertTrue(first != "Game 01", "the page has scrolled: the first in view is $first")
            val reads = fake.calls.size
            runOnIdle { harness.libraryView.choose(LibraryViewMode.Grid) }
            waitForIdle()
            assertTrue(first in gamesInView(), "in view in the grid: ${gamesInView()}")
            assertEquals(reads, fake.calls.size, "switching read nothing: ${fake.calls.drop(reads)}")
        }

    @Test
    fun onATabletAModeChangedUnderAPageScrolledDeepKeepsTheFirstGameInViewBothWays() =
        runComposeUiTest {
            val (harness, fake) = screen(LibraryViewMode.Grid, PageFrame(width = 840.dp, height = 800.dp))
            scrollDown(3)
            val first = gamesInView().first()
            assertTrue(first != "Game 01", "the page has scrolled: the first in view is $first")
            val reads = fake.calls.size
            runOnIdle { harness.libraryView.choose(LibraryViewMode.List) }
            waitForIdle()
            assertTrue(first in gamesInView(), "$first is still in view, now as a row: ${gamesInView()}")
            runOnIdle { harness.libraryView.choose(LibraryViewMode.Grid) }
            waitForIdle()
            assertTrue(first in gamesInView(), "and as a cover again: ${gamesInView()}")
            assertEquals(reads, fake.calls.size, "switching read nothing: ${fake.calls.drop(reads)}")
        }

    @Test
    fun atTheTopTheToolbarAndTheFirstGameStayWhereTheyAre() =
        runComposeUiTest {
            screen(LibraryViewMode.Grid)
            onNodeWithContentDescription("List").performClick()
            waitForIdle()
            onNodeWithContentDescription("Grid").assertIsDisplayed()
            assertEquals("Game 01", gamesInView().first())
        }
}
