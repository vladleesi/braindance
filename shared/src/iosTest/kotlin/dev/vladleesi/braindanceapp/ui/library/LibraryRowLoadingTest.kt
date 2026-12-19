// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.repository.LibraryPage
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SECOND_PAGE = "next"

/** Criterion 29: the first load shows rows where the loaded rows go, and the next page shows one row. */
@OptIn(ExperimentalTestApi::class)
class LibraryRowLoadingTest {
    private val games = (1L..30L).map { game(it, "Game ${it.toString().padStart(2, '0')}", LibraryStatus.Playing) }

    private fun fake(): FakeLibraryRepository {
        val fake = fakeLibrary(summary(playing = games.size), games)
        fake.shelfPage = { request ->
            val first = games.take(12)
            if (request.cursor == null) {
                LibraryRead.Value(LibraryPage(first, games.size, SECOND_PAGE))
            } else {
                LibraryRead.Value(LibraryPage(games.drop(12), games.size, null))
            }
        }
        return fake
    }

    @Test
    fun theFirstLoadFillsThePageWithRowsAtTheLoadedPitch() =
        runComposeUiTest {
            val gated = GatedLibrary(fake())
            showPage(
                ScreenHarness(view = LibraryViewMode.List),
                PageFrame(),
            ) { LibraryScreen(Modifier, utcParts(gated)) }
            onNodeWithContentDescription("Loading your library").assertExists()
            val placeholders = skeletonRows()
            assertTrue(placeholders.size >= 3, "rows fill the page: ${placeholders.size}")
            assertTrue(
                placeholders.last().boundsInRoot.bottom >= frameBounds().bottom,
                "the last placeholder reaches the bottom of the page",
            )
            val pitches = placeholders.zipWithNext { above, below -> below.boundsInRoot.top - above.boundsInRoot.top }
            for (pitch in pitches) assertEquals(81f, pitch / density.density, 0.5f, "a placeholder's pitch")
            for (placeholder in placeholders) assertEquals(81f, placeholder.size.height / density.density, 0.5f)
        }

    @Test
    fun theLoadedRowsHaveTheSamePitchAsThePlaceholders() =
        runComposeUiTest {
            val gated = GatedLibrary(fake())
            showPage(
                ScreenHarness(view = LibraryViewMode.List),
                PageFrame(),
            ) { LibraryScreen(Modifier, utcParts(gated)) }
            val placeholderHeight = skeletonRows().first().size.height
            gated.firstPage.complete(Unit)
            waitForIdle()
            val row = onNodeWithContentDescription("Game 01, Playing, Added Dec 14").fetchSemanticsNode()
            assertEquals(placeholderHeight, row.size.height, "the row is as tall as the placeholder it replaces")
        }

    @Test
    fun theNextPageShowsOneRowOfPlaceholderAfterTheLoadedOnesAndBeforeTheClosingRule() =
        runComposeUiTest {
            val gated = GatedLibrary(fake())
            gated.firstPage.complete(Unit)
            showPage(ScreenHarness(view = LibraryViewMode.List), PageFrame(height = 640.dp)) {
                LibraryScreen(Modifier, utcParts(gated))
            }
            repeat(6) { onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() } }
            waitForIdle()
            val placeholders = skeletonRows()
            assertEquals(1, placeholders.size, "one placeholder row while the next page is read")
            val lastRow = onNodeWithContentDescription("Game 12", substring = true).fetchSemanticsNode()
            assertEquals(
                lastRow.boundsInRoot.bottom,
                placeholders.single().boundsInRoot.top,
                1f,
                "right after the rows",
            )
            val closing = rowRules().last()
            assertEquals(
                placeholders.single().boundsInRoot.bottom,
                closing.boundsInRoot.top,
                1f,
                "then the closing rule",
            )
            gated.nextPage.complete(Unit)
            waitForIdle()
            assertEquals(0, skeletonRows().size, "the page's rows replaced it")
        }
}
