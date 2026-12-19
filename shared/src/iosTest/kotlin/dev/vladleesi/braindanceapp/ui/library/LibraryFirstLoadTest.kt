// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.repository.LibraryPage
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.data.repository.ListEntry
import dev.vladleesi.braindanceapp.data.repository.ListGamesResult
import dev.vladleesi.braindanceapp.data.repository.ListHeader
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.persistence.library.SyncStatus
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.ui.components.library.CARD_SKELETON_TAG
import dev.vladleesi.braindanceapp.ui.components.library.ROW_SKELETON_TAG
import dev.vladleesi.braindanceapp.ui.screens.LibraryListScreen
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-000000000001"

/** Items compared: three lines of a two-column grid, so a drift of a pixel a row shows. */
private const val ITEMS = 6
private const val LONG_DESCRIPTION =
    "Games to play together on a Friday night. Anything with two players on one couch, and a few for three or four."

/**
 * The first read of a page (round 1, B): the toolbar is there with a bar for its count, so the placeholders sit where
 * the games land and nothing moves when they arrive.
 */
@OptIn(ExperimentalTestApi::class)
class LibraryFirstLoadTest {
    private val games = (1L..12L).map { game(it, "Game ${it.toString().padStart(2, '0')}", LibraryStatus.Playing) }

    private fun fake(): FakeLibraryRepository = fakeLibrary(summary(playing = games.size), games)

    private fun fakeWithList(): FakeLibraryRepository =
        fakeLibrary(summary(playing = games.size, lists = listOf(list(LIST_ID, "Co-op nights", games.size))), games)

    private fun ComposeUiTest.library(
        mode: LibraryViewMode,
        gated: GatedLibrary,
        harness: ScreenHarness = ScreenHarness(view = mode),
    ): ScreenHarness {
        showPage(harness) { LibraryScreen(Modifier, utcParts(gated)) }
        return harness
    }

    private fun ComposeUiTest.listPage(
        mode: LibraryViewMode,
        gated: GatedLibrary,
        library: FakeLibraryRepository,
    ) {
        library.listPage = {
            val header = ListHeader(LIST_ID, "Co-op nights", null, games.size)
            val listed = games.map { ListEntry(it.gameId, it.standing, it.facts, it.addedAt, it.readSequence) }
            LibraryRead.Value(ListGamesResult(header, LibraryPage(listed, games.size, null)))
        }
        showPage(ScreenHarness(view = mode)) { LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, utcParts(gated)) }
    }

    private fun ComposeUiTest.assertToolbarShowsNoCount(sort: String = "Recently added") {
        onNodeWithContentDescription("Sort by, $sort").assertExists()
        onNodeWithContentDescription("Grid").assertExists()
        onNodeWithContentDescription("List").assertExists()
        onNodeWithContentDescription("Search this page").assertExists()
        onNodeWithContentDescription("Loading your library").assertExists()
        val count =
            SemanticsMatcher("a count of games") { node ->
                SemanticsProperties.Text in node.config &&
                    node.config[SemanticsProperties.Text].any { Regex("[0-9,]+ games?").matches(it.text) }
            }
        assertEquals(0, onAllNodes(count, useUnmergedTree = true).fetchSemanticsNodes().size, "no count yet")
    }

    private fun List<SemanticsNode>.tops(
        count: Int,
        density: Float,
    ): List<Float> = take(count).map { it.boundsInRoot.top / density }

    private fun ComposeUiTest.firstRowsInOrder(): List<SemanticsNode> =
        onAllNodes(hasClickAction() and hasContentDescription("Game ", substring = true))
            .fetchSemanticsNodes()
            .sortedWith(compareBy({ it.boundsInRoot.top.toInt() }, { it.boundsInRoot.left }))

    private fun assertSameTops(
        placeholders: List<Float>,
        loaded: List<Float>,
    ) {
        // The page shows what fits: with a banner or a description there is room for fewer, and four reach a second
        // line.
        val compared = minOf(ITEMS, placeholders.size, loaded.size)
        assertTrue(compared >= 4, "enough to compare: $placeholders and $loaded")
        // Half a pixel at most, in whatever unit the tops are in: a rounding a row is a pixel or more at a density of
        // 3.5, and at a density of 1 a dp is a pixel.
        for ((index, top) in placeholders.take(compared).withIndex()) {
            assertEquals(
                top,
                loaded[index],
                0.5f,
                "item $index sits where its placeholder was: $placeholders then $loaded",
            )
        }
    }

    @Test
    fun theToolbarStaysWithABarForTheCountWhileAListLoads() =
        runComposeUiTest {
            library(LibraryViewMode.List, GatedLibrary(fake()))
            assertToolbarShowsNoCount()
            assertTrue(skeletonRows().isNotEmpty(), "and rows of placeholder")
        }

    @Test
    fun theToolbarStaysWithABarForTheCountWhileAGridLoads() =
        runComposeUiTest {
            library(LibraryViewMode.Grid, GatedLibrary(fake()))
            assertToolbarShowsNoCount()
            assertTrue(skeletonCards().isNotEmpty(), "and cards of placeholder")
        }

    @Test
    fun theRowsLandWhereTheirPlaceholdersWere() =
        runComposeUiTest {
            val gated = GatedLibrary(fake())
            library(LibraryViewMode.List, gated)
            val placeholders = skeletonRows().tops(ITEMS, density.density)
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertSameTops(placeholders, firstRowsInOrder().tops(ITEMS, density.density))
            assertTrue(onAllNodes(hasText("12 games")).fetchSemanticsNodes().isNotEmpty(), "and the count has come")
        }

    @Test
    fun theCardsLandWhereTheirPlaceholdersWere() =
        runComposeUiTest {
            val gated = GatedLibrary(fake())
            library(LibraryViewMode.Grid, gated)
            val placeholders = skeletonCards().tops(ITEMS, density.density)
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertSameTops(placeholders, firstRowsInOrder().tops(ITEMS, density.density))
        }

    @Test
    fun aListPagesRowsLandWhereTheirPlaceholdersWere() =
        runComposeUiTest {
            val library = fakeWithList()
            val gated = GatedLibrary(library)
            listPage(LibraryViewMode.List, gated, library)
            assertToolbarShowsNoCount(sort = "List order")
            val placeholders = skeletonRows().tops(ITEMS, density.density)
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertSameTops(placeholders, firstRowsInOrder().tops(ITEMS, density.density))
        }

    @Test
    fun aListPagesCardsLandWhereTheirPlaceholdersWere() =
        runComposeUiTest {
            val library = fakeWithList()
            val gated = GatedLibrary(library)
            listPage(LibraryViewMode.Grid, gated, library)
            assertToolbarShowsNoCount(sort = "List order")
            val placeholders = skeletonCards().tops(ITEMS, density.density)
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertSameTops(placeholders, firstRowsInOrder().tops(ITEMS, density.density))
        }

    @Test
    fun aSortChosenWhileItLoadsIsTheOneItLoadsWith() =
        runComposeUiTest {
            val library = fake()
            val gated = GatedLibrary(library)
            library(LibraryViewMode.List, gated)
            onNodeWithContentDescription("Sort by, Recently added").performClick()
            waitForIdle()
            onNodeWithText("Name", useUnmergedTree = true).performClick()
            waitForIdle()
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertEquals(LibrarySort.Name, library.shelfRequests.last().sort)
            onNodeWithContentDescription("Sort by, Name").assertExists()
            assertTrue(firstRowsInOrder().size >= 4, "the games came")
        }

    @Test
    fun aSearchTypedWhileItLoadsIsTheOneItLoadsWith() =
        runComposeUiTest {
            val library = fake()
            val gated = GatedLibrary(library)
            library(LibraryViewMode.List, gated)
            onNodeWithContentDescription("Search this page").performTextInput("Game 07")
            waitForIdle()
            gated.firstPage.complete(Unit)
            waitForIdle()
            waitUntil(timeoutMillis = 3_000) { library.shelfRequests.any { it.query == "Game 07" } }
            waitForIdle()
            assertEquals(1, firstRowsInOrder().size, "only the game searched for")
            onNodeWithContentDescription("Search this page").assertExists()
        }

    @Test
    fun theViewChosenWhileItLoadsChangesTheShapeOfThePlaceholders() =
        runComposeUiTest {
            val gated = GatedLibrary(fake())
            val harness = library(LibraryViewMode.List, gated)
            assertTrue(skeletonRows().isNotEmpty() && skeletonCards().isEmpty())
            onNodeWithContentDescription("Grid").performClick()
            waitForIdle()
            assertTrue(skeletonCards().isNotEmpty() && skeletonRows().isEmpty(), "now cards")
            assertEquals(listOf(LibraryViewMode.Grid), harness.savedViews)
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertTrue(firstRowsInOrder().size >= 4, "and the load was not broken")
        }

    private fun ComposeUiTest.offlineLibrary(
        mode: LibraryViewMode,
        gated: GatedLibrary,
    ) {
        val sync = FakeLibrarySync().apply { mutableStatus.value = SyncStatus.Offline(pending = 0) }
        showPage(ScreenHarness(view = mode)) { LibraryScreen(Modifier, utcParts(gated, sync)) }
    }

    @Test
    fun anOfflineBannerIsDrawnWhileItLoadsAndTheRowsLandWhereTheirPlaceholdersWere() =
        runComposeUiTest {
            val gated = GatedLibrary(fake())
            offlineLibrary(LibraryViewMode.List, gated)
            onNodeWithText("You're offline. Showing your library as last synced.").assertExists()
            val placeholders = skeletonRows().tops(ITEMS, density.density)
            gated.firstPage.complete(Unit)
            waitForIdle()
            onNodeWithText("You're offline. Showing your library as last synced.").assertExists()
            assertSameTops(placeholders, firstRowsInOrder().tops(ITEMS, density.density))
        }

    @Test
    fun anOfflineBannerIsDrawnWhileItLoadsAndTheCardsLandWhereTheirPlaceholdersWere() =
        runComposeUiTest {
            val gated = GatedLibrary(fake())
            offlineLibrary(LibraryViewMode.Grid, gated)
            onNodeWithText("You're offline. Showing your library as last synced.").assertExists()
            val placeholders = skeletonCards().tops(ITEMS, density.density)
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertSameTops(placeholders, firstRowsInOrder().tops(ITEMS, density.density))
        }

    private fun ComposeUiTest.describedListPage(
        mode: LibraryViewMode,
        gated: GatedLibrary,
        library: FakeLibraryRepository,
        sync: FakeLibrarySync = FakeLibrarySync(),
    ) {
        library.listPage = {
            val header = ListHeader(LIST_ID, "Co-op nights", LONG_DESCRIPTION, games.size)
            val listed = games.map { ListEntry(it.gameId, it.standing, it.facts, it.addedAt, it.readSequence) }
            LibraryRead.Value(ListGamesResult(header, LibraryPage(listed, games.size, null)))
        }
        showPage(ScreenHarness(view = mode)) {
            LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, utcParts(gated, sync))
        }
    }

    private fun described(): FakeLibraryRepository =
        fakeLibrary(
            summary(
                playing = games.size,
                lists = listOf(list(LIST_ID, "Co-op nights", games.size).copy(description = LONG_DESCRIPTION)),
            ),
            games,
        )

    @Test
    fun aListsDescriptionKnownFromTheOverviewIsDrawnWhileItLoadsAndTheRowsLandWhereTheirPlaceholdersWere() =
        runComposeUiTest {
            val library = described()
            val gated = GatedLibrary(library)
            describedListPage(LibraryViewMode.List, gated, library)
            onNodeWithText(LONG_DESCRIPTION).assertExists()
            val placeholders = skeletonRows().tops(ITEMS, density.density)
            gated.firstPage.complete(Unit)
            waitForIdle()
            onNodeWithText(LONG_DESCRIPTION).assertExists()
            assertSameTops(placeholders, firstRowsInOrder().tops(ITEMS, density.density))
        }

    @Test
    fun aListsDescriptionKnownFromTheOverviewIsDrawnWhileItLoadsAndTheCardsLandWhereTheirPlaceholdersWere() =
        runComposeUiTest {
            val library = described()
            val gated = GatedLibrary(library)
            describedListPage(LibraryViewMode.Grid, gated, library)
            onNodeWithText(LONG_DESCRIPTION).assertExists()
            val placeholders = skeletonCards().tops(ITEMS, density.density)
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertSameTops(placeholders, firstRowsInOrder().tops(ITEMS, density.density))
        }

    @Test
    fun aListPageWithABannerAndADescriptionKeepsBothAboveItsPlaceholders() =
        runComposeUiTest {
            val library = described()
            val gated = GatedLibrary(library)
            val sync = FakeLibrarySync().apply { mutableStatus.value = SyncStatus.Offline(pending = 2) }
            describedListPage(LibraryViewMode.List, gated, library, sync)
            onNodeWithText(LONG_DESCRIPTION).assertExists()
            val placeholders = skeletonRows().tops(ITEMS, density.density)
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertSameTops(placeholders, firstRowsInOrder().tops(ITEMS, density.density))
        }

    @Test
    fun theCountBarGrowsWithTheTextSoTheRowsStillLandWhereTheirPlaceholdersWere() =
        runComposeUiTest {
            // At 412 dp a fixed bar leaves room for the sort and the toggle beside it, and the loaded count, which
            // grows with the text, does not: the loaded toolbar is a line taller, and everything under it moves.
            for (scale in listOf(1.3f, 1.5f, 2f, 3f)) {
                val gated = GatedLibrary(fake())
                showPage(ScreenHarness(view = LibraryViewMode.List), PageFrame(width = 412.dp, fontScale = scale)) {
                    LibraryScreen(Modifier, utcParts(gated))
                }
                // Only the first: a loaded row grows with the text and a placeholder keeps its pitch, so the later
                // ones drift.
                val placeholders = skeletonRows().tops(1, density.density)
                gated.firstPage.complete(Unit)
                waitForIdle()
                assertEquals(
                    placeholders,
                    firstRowsInOrder().tops(1, density.density),
                    "at ${scale}x the first row lands where its placeholder was",
                )
            }
        }

    @Test
    fun theCardsLandOnTheSamePixelsAtAFractionalDensity() =
        runComposeUiTest {
            // At 3.5 px a dp, two separate lines of a title round apart from one text of two lines, a pixel a row.
            val gated = GatedLibrary(fake())
            showPage(ScreenHarness(view = LibraryViewMode.Grid), PageFrame(density = 3.5f)) {
                LibraryScreen(Modifier, utcParts(gated))
            }
            val placeholders = skeletonCards().tops(ITEMS, 1f)
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertSameTops(placeholders, firstRowsInOrder().tops(ITEMS, 1f))
        }

    @Test
    fun aFocusedSearchStaysFocusedThroughTheEndOfTheLoad() =
        runComposeUiTest {
            val gated = GatedLibrary(fake())
            library(LibraryViewMode.List, gated)
            onNode(hasSetTextAction()).performClick()
            waitForIdle()
            assertTrue(
                onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.Focused],
                "focused while loading",
            )
            gated.firstPage.complete(Unit)
            waitForIdle()
            assertTrue(
                onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.Focused],
                "and after it",
            )
        }

    @Test
    fun anOpenSortMenuStaysOpenThroughTheEndOfTheLoad() =
        runComposeUiTest {
            val gated = GatedLibrary(fake())
            library(LibraryViewMode.List, gated)
            onNodeWithContentDescription("Sort by, Recently added").performClick()
            waitForIdle()
            onNodeWithText("Name", useUnmergedTree = true).assertExists()
            gated.firstPage.complete(Unit)
            waitForIdle()
            onNodeWithText("Name", useUnmergedTree = true).assertExists()
        }

    /** Every node under [node], itself too, in the tree it came from. */
    private fun SemanticsNode.withDescendants(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.withDescendants() }

    private fun SemanticsNode.saysSomething(): Boolean {
        val config = config
        val hasTextProperty = SemanticsProperties.Text in config
        val text = hasTextProperty && config[SemanticsProperties.Text].any { it.text.isNotEmpty() }
        val editable =
            SemanticsProperties.EditableText in config && config[SemanticsProperties.EditableText].text.isNotEmpty()
        val described =
            SemanticsProperties.ContentDescription in config &&
                config[SemanticsProperties.ContentDescription].any { it.isNotEmpty() }
        return text || editable || described
    }

    private fun ComposeUiTest.assertNothingSaidUnder(tag: String) {
        for (unmerged in listOf(false, true)) {
            val roots = onAllNodes(hasTestTag(tag), useUnmergedTree = unmerged).fetchSemanticsNodes()
            assertTrue(roots.isNotEmpty(), "there are placeholders tagged $tag (unmerged tree: $unmerged)")
            for (node in roots.flatMap { it.withDescendants() }) {
                assertTrue(
                    !node.saysSomething(),
                    "a placeholder says something (unmerged tree: $unmerged): ${node.config}",
                )
            }
        }
    }

    @Test
    fun theGridsPlaceholderCardsSayNothingToAScreenReader() =
        runComposeUiTest {
            library(LibraryViewMode.Grid, GatedLibrary(fake()))
            assertNothingSaidUnder(CARD_SKELETON_TAG)
            val hidden =
                onAllNodes(hasTestTag(CARD_SKELETON_TAG)).fetchSemanticsNodes().flatMap { it.withDescendants() }
            assertTrue(
                hidden.any { SemanticsProperties.HideFromAccessibility in it.config },
                "a placeholder card is hidden from assistive technology, as a row is",
            )
            onNodeWithContentDescription("Loading your library").assertExists()
        }

    @Test
    fun theListsPlaceholderRowsAndTheCountBarSayNothingToAScreenReader() =
        runComposeUiTest {
            library(LibraryViewMode.List, GatedLibrary(fake()))
            assertNothingSaidUnder(ROW_SKELETON_TAG)
            val sample =
                SemanticsMatcher("the count's sample") { node ->
                    SemanticsProperties.Text in node.config &&
                        node.config[SemanticsProperties.Text].any { it.text.contains("88") }
                }
            for (unmerged in listOf(false, true)) {
                assertEquals(
                    0,
                    onAllNodes(sample, useUnmergedTree = unmerged).fetchSemanticsNodes().size,
                    "the count's sample",
                )
            }
            onNodeWithContentDescription("Loading your library").assertExists()
        }

    @Test
    fun theBarsOfAPlaceholderCardAreLinesAsWideAsTheCardAsTheyWere() =
        runComposeUiTest {
            library(LibraryViewMode.Grid, GatedLibrary(fake()))
            val card = skeletonCards().first().boundsInRoot
            val first =
                skeletonBars().filter {
                    it.boundsInRoot.left >= card.left - 1f &&
                        it.boundsInRoot.right <= card.right + 1f
                }
            assertEquals(3, first.take(3).size, "the title's two bars and the label's")
            val widths = first.take(3).map { it.boundsInRoot.width / card.width }
            for ((expected, actual) in listOf(0.9f, 0.7f, 0.4f).zip(widths)) {
                assertEquals(expected, actual, 0.02f, "bar widths of a card: $widths")
            }
        }
}
