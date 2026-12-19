// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.repository.GameRecord
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.repository.LibraryPage
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.LibrarySummary
import dev.vladleesi.braindanceapp.data.repository.ListEntry
import dev.vladleesi.braindanceapp.data.repository.ListGamesResult
import dev.vladleesi.braindanceapp.data.repository.ListHeader
import dev.vladleesi.braindanceapp.data.repository.ShelfEntry
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGameRow
import dev.vladleesi.braindanceapp.ui.components.library.LibraryRowLead
import dev.vladleesi.braindanceapp.ui.screens.LibraryListScreen
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val ZELDA_ROW = "Zelda, Playing, Added Dec 14"
private const val HADES_ROW = "Hades, Completed, Added Nov 2, 2025"
private const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-000000000001"

/** Whether the one line of a text is all there: nothing of it runs past the room it was laid out in. */
private fun TextLayoutResult.isWhole(): Boolean = lineCount == 1 && getLineRight(0) <= size.width + 0.5f

/** The Library's rows (criteria 26 to 28): what a row shows, how it measures, and what its one button does. */
@OptIn(ExperimentalTestApi::class)
class LibraryRowsTest {
    private val entries =
        listOf(
            game(1, "Zelda", LibraryStatus.Playing),
            game(2, "Hades", LibraryStatus.Completed, addedAt = "2025-11-02T10:00:00Z"),
        )

    private fun ComposeUiTest.rows(
        harness: ScreenHarness = ScreenHarness(view = LibraryViewMode.List),
        frame: PageFrame = PageFrame(),
        shelf: List<ShelfEntry> = entries,
        overview: LibrarySummary = summary(playing = 1, completed = 1, wishlist = 1),
        haptics: RecordedHaptics = RecordedHaptics(),
    ): FakeLibraryRepository {
        val library = fakeLibrary(overview, shelf)
        // The picker reads a game from the library's memory first, so each stands where its row says.
        library.setGames(shelf.associate { it.gameId to GameRecord(it.standing, emptySet()) })
        showPage(harness, frame) { WithHaptics(haptics) { LibraryScreen(Modifier, utcParts(library)) } }
        return library
    }

    @Test
    fun aRowSaysWhereTheGameStandsAndWhenItWasAddedInDeviceDays() =
        runComposeUiTest {
            rows()
            onNodeWithContentDescription(ZELDA_ROW).assertExists()
            onNodeWithContentDescription(HADES_ROW).assertExists()
            onNodeWithText("Playing ·", useUnmergedTree = true).assertExists()
            onNodeWithText("Added Dec 14", useUnmergedTree = true).assertExists()
            onNodeWithText("Added Nov 2, 2025", useUnmergedTree = true).assertExists()
        }

    @Test
    fun theYearShowsOnlyWhenItIsNotTheCurrentOne() =
        runComposeUiTest {
            rows(ScreenHarness(view = LibraryViewMode.List, today = LocalDate(2027, 1, 2)))
            onNodeWithContentDescription("Zelda, Playing, Added Dec 14, 2026").assertExists()
            onNodeWithContentDescription("Hades, Completed, Added Nov 2, 2025").assertExists()
        }

    @Test
    fun aRowWithoutADateSaysNoneAndKeepsItsShape() =
        runComposeUiTest {
            val facts = LibraryGameFacts("Zelda", null, null, adult = false)
            val item = LibraryItem(1, GameStanding.InCollection(LibraryStatus.Playing), facts, addedOn = null)
            showPage(ScreenHarness(view = LibraryViewMode.List)) {
                LibraryGameRow(item, LibraryRowLead("Playing", icon = null), onOpen = {}, onQuickAction = {})
            }
            onNodeWithContentDescription("Zelda, Playing").assertExists()
            assertEquals(
                0,
                onAllNodes(hasText("Added", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size,
            )
            onNodeWithText("Playing", useUnmergedTree = true).assertExists()
        }

    @Test
    fun aRowIsTheFramesSizeWithAHairlineAboveItAndOneAfterTheLast() =
        runComposeUiTest {
            rows()
            val unit = density
            val zelda = onNodeWithContentDescription(ZELDA_ROW).fetchSemanticsNode()
            val hades = onNodeWithContentDescription(HADES_ROW).fetchSemanticsNode()
            // 1 for the hairline, 64 for the cover and 8 over and under it.
            assertEquals(81f, zelda.size.height / unit.density, 0.5f, "the row's height")
            assertEquals(81f, (hades.boundsInRoot.top - zelda.boundsInRoot.top) / unit.density, 0.5f, "the pitch")
            val column = frameBounds()
            assertEquals(16f, (zelda.boundsInRoot.left - column.left) / unit.density, 0.5f, "the page's gutter")
            assertEquals(16f, (column.right - zelda.boundsInRoot.right) / unit.density, 0.5f, "on both sides")

            val rules = rowRules()
            assertEquals(3, rules.size, "one above each row and one after the last")
            assertEquals(zelda.boundsInRoot.top, rules[0].boundsInRoot.top, 1f)
            assertEquals(hades.boundsInRoot.top, rules[1].boundsInRoot.top, 1f)
            assertEquals(hades.boundsInRoot.bottom, rules[2].boundsInRoot.bottom, 1f, "the closing rule ends the list")
            for (rule in rules) assertEquals(1f, rule.size.height / unit.density, 0.1f)

            // The cover is 48 wide with 12 between it and the words.
            val title = onNodeWithText("Zelda", useUnmergedTree = true).fetchSemanticsNode()
            assertEquals(60f, (title.boundsInRoot.left - zelda.boundsInRoot.left) / unit.density, 0.5f, "title offset")
        }

    @Test
    fun theRowsStartBelowTheToolbarWithTheRoomTheGridKeepsBetweenItsLines() =
        runComposeUiTest {
            rows()
            val search = onNodeWithContentDescription("Search this page").fetchSemanticsNode().boundsInRoot
            val first = onNodeWithContentDescription(ZELDA_ROW).fetchSemanticsNode().boundsInRoot
            assertEquals(20f, (first.top - search.bottom) / density.density, 1f, "the room under the toolbar")
            val tabs = onNodeWithContentDescription("Collection, 2").fetchSemanticsNode().boundsInRoot
            val chips = onNodeWithContentDescription("All games, 2").fetchSemanticsNode().boundsInRoot
            assertEquals(20f, (chips.top - tabs.bottom) / density.density, 3f, "and the lines above keep theirs")
        }

    @Test
    fun aRowSetsTheTitleAndTheLineUnderItAsTheFrameDoes() =
        runComposeUiTest {
            rows()
            val title = onNodeWithText("Zelda", useUnmergedTree = true).textLayout()
            assertEquals(15.sp, title.layoutInput.style.fontSize)
            assertEquals(FontWeight.SemiBold, title.layoutInput.style.fontWeight)
            assertEquals(1, title.lineCount)
            val meta = onNodeWithText("Added Dec 14", useUnmergedTree = true).textLayout()
            assertEquals(13.sp, meta.layoutInput.style.fontSize)
            // The words and the date share a line, the date after the words.
            val lead = onNodeWithText("Playing ·", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val date = onNodeWithText("Added Dec 14", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue(abs(lead.top - date.top) <= 2f && date.left > lead.right, "one line: $lead then $date")
        }

    @Test
    fun aLongTitleIsCutOnOneLineAndTheDateStaysWhole() =
        runComposeUiTest {
            val long = "A game whose name goes on and on past the end of any phone's line, with a subtitle"
            rows(shelf = listOf(game(1, long, LibraryStatus.Playing)), overview = summary(playing = 1))
            val title = onNodeWithText(long, useUnmergedTree = true).textLayout()
            assertEquals(1, title.lineCount)
            assertTrue(title.isLineEllipsized(0), "the title is cut with an ellipsis")
            val date = onNodeWithText("Added Dec 14", useUnmergedTree = true).textLayout()
            assertTrue(date.isWhole(), "the date is whole")
        }

    @Test
    fun largeTextMakesTheRowTallerAndTheDateStillWholeOnOneLine() =
        runComposeUiTest {
            rows(frame = PageFrame(fontScale = 2f))
            val row = onNodeWithContentDescription(ZELDA_ROW).fetchSemanticsNode()
            val dp = row.size.height / density.density
            assertTrue(dp > 90f, "the row grows with the text: $dp dp")
            val date = onNodeWithText("Added Dec 14", useUnmergedTree = true)
            assertEquals(1, date.textLayout().lineCount)
            assertTrue(date.textLayout().isWhole(), "the date is cut: ${date.fetchSemanticsNode().boundsInRoot}")
            val bounds = date.fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.right <= frameBounds().right, "inside the page: $bounds")
            // The title stays on one line however big the text.
            assertEquals(1, onNodeWithText("Zelda", useUnmergedTree = true).textLayout().lineCount)
        }

    @Test
    fun theLineBreaksBetweenItsPartsAndNotInsideOneAtLargeText() =
        runComposeUiTest {
            val wishlisted = listOf(game(1, "Zelda", LibraryStatus.Wishlist))
            rows(frame = PageFrame(fontScale = 2f), shelf = wishlisted, overview = summary(wishlist = 1))
            onNodeWithContentDescription("Wishlist, 1").performClick()
            waitForIdle()
            val lead = onNodeWithText("To be announced ·", useUnmergedTree = true)
            val date = onNodeWithText("Added Dec 14", useUnmergedTree = true)
            assertEquals(1, date.textLayout().lineCount, "the date is whole")
            assertTrue(date.textLayout().isWhole(), "the date is cut: ${date.fetchSemanticsNode().boundsInRoot}")
            val leadBounds = lead.fetchSemanticsNode().boundsInRoot
            val dateBounds = date.fetchSemanticsNode().boundsInRoot
            assertTrue(
                dateBounds.top >= leadBounds.bottom - 1f,
                "the date moved under the words: $leadBounds $dateBounds",
            )
        }

    @Test
    fun aGridHasNoHairlines() =
        runComposeUiTest {
            rows(ScreenHarness(view = LibraryViewMode.Grid))
            assertEquals(0, rowRules().size)
            onNodeWithContentDescription("Zelda, Playing").assertExists()
        }

    @Test
    fun aRowIsOneButtonNamedForTheGameWhereItStandsAndTheDate() =
        runComposeUiTest {
            rows()
            val row = onNodeWithContentDescription(ZELDA_ROW)
            row.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            row.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
            row.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
            // One node for the game, and no other node that speaks its words.
            assertEquals(1, onAllNodes(hasContentDescription("Zelda", substring = true)).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasText("Added Dec 14")).fetchSemanticsNodes().size)
        }

    @Test
    fun anAdultGameIsNamedAdultAndShowsNoArt() =
        runComposeUiTest {
            rows(shelf = listOf(game(1, "Hades", LibraryStatus.Playing, adult = true)), overview = summary(playing = 1))
            onNodeWithContentDescription("Hades, Adult, Playing, Added Dec 14").assertExists()
        }

    @Test
    fun theWishlistLeadsWithTheReleaseAndTheListPageSaysWhereAGameStands() =
        runComposeUiTest {
            rows(shelf = listOf(game(1, "Zelda", LibraryStatus.Wishlist)), overview = summary(wishlist = 1))
            onNodeWithContentDescription("Wishlist, 1").performClick()
            waitForIdle()
            onNodeWithContentDescription("Zelda, To be announced, Added Dec 14").assertExists()
        }

    @Test
    fun aListPageUsesTheListsOwnDateAndSaysWhereEachGameStands() =
        runComposeUiTest {
            val library = fakeLibrary(summary(playing = 1, lists = listOf(list(LIST_ID, "Co-op nights", games = 3))))
            val zelda = game(1, "Zelda", LibraryStatus.Playing)
            val hades = game(2, "Hades", LibraryStatus.Wishlist)
            val celeste = game(3, "Celeste", null)
            library.listPage = {
                val header = ListHeader(LIST_ID, "Co-op nights", null, 3)
                val listed =
                    listOf(zelda, hades, celeste).mapIndexed { index, entry ->
                        ListEntry(entry.gameId, entry.standing, entry.facts, entry.addedAt, entry.readSequence)
                            .copy(addedAt = Instant.parse("2026-12-0${index + 1}T10:00:00Z"))
                    }
                LibraryRead.Value(ListGamesResult(header, LibraryPage(listed, 3, null)))
            }
            val harness = ScreenHarness(view = LibraryViewMode.List)
            showPage(harness) { LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, utcParts(library)) }
            onNodeWithContentDescription("Zelda, Playing, Added Dec 1").assertExists()
            onNodeWithContentDescription("Hades, On wishlist, Added Dec 2").assertExists()
            onNodeWithContentDescription("Celeste, Not in your library, Added Dec 3").assertExists()
        }

    @Test
    fun aTapOpensTheGame() =
        runComposeUiTest {
            val harness = ScreenHarness(view = LibraryViewMode.List)
            rows(harness)
            onNodeWithContentDescription(ZELDA_ROW).performClick()
            waitForIdle()
            assertEquals(GameDetailsRoute(1), harness.stack().last())
            assertEquals(0, onAllNodes(hasText("Pick one")).fetchSemanticsNodes().size)
        }

    @Test
    fun aLongPressBuzzesAndOpensThePickerForThatGame() =
        runComposeUiTest {
            val haptics = RecordedHaptics()
            val harness = ScreenHarness(view = LibraryViewMode.List)
            rows(harness, haptics = haptics)
            onNodeWithContentDescription(HADES_ROW).performTouchInput { longClick() }
            waitForIdle()
            onNodeWithText("Pick one").assertExists()
            assertTrue(haptics.types.isNotEmpty() && haptics.types.all { it == HapticFeedbackType.LongPress }, "a buzz")
            assertTrue(harness.stack().last() !is GameDetailsRoute, "a long press opens no game")
        }

    @Test
    fun theScreenReaderActionOpensThePicker() =
        runComposeUiTest {
            rows()
            val action =
                onNodeWithContentDescription(ZELDA_ROW)
                    .fetchSemanticsNode()
                    .config[SemanticsActions.CustomActions]
                    .single { it.label == "Change status or lists for Zelda" }
            assertTrue(runOnIdle { action.action() })
            waitForIdle()
            onNodeWithText("Pick one").assertExists()
        }

    @Test
    fun aRowHasNoMoreButton() =
        runComposeUiTest {
            rows()
            val named = hasContentDescription("Change status or lists", substring = true) and hasClickAction()
            assertEquals(0, onAllNodes(named).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasContentDescription("More", substring = true)).fetchSemanticsNodes().size)
        }

    @Test
    fun anUnavailableGameOpensThePickerOnATapWhereItCanBeRemoved() =
        runComposeUiTest {
            val gone: ShelfEntry = game(7, "gone", LibraryStatus.Playing).copy(facts = null)
            val harness = ScreenHarness(view = LibraryViewMode.List)
            rows(harness, shelf = listOf(gone), overview = summary(playing = 1))
            val name = "Unavailable game, IGDB no longer lists this game., Added Dec 14"
            val row = onNodeWithContentDescription(name)
            val action = row.fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
            assertEquals("Remove this unavailable game", action.label)
            row.performClick()
            waitForIdle()
            onNodeWithText("Pick one").assertExists()
            assertTrue(harness.stack().last() !is GameDetailsRoute, "no game page for a game IGDB lost")
        }

    @Test
    fun focusReturnsToTheRowWhenThePickerIsDone() =
        runComposeUiTest {
            rows()
            onNodeWithContentDescription(ZELDA_ROW).performTouchInput { longClick() }
            waitForIdle()
            onNodeWithText("Pick one").assertExists()
            onNodeWithText("Done").performClick()
            waitForIdle()
            assertEquals(0, onAllNodes(hasText("Pick one")).fetchSemanticsNodes().size)
            onNodeWithContentDescription(ZELDA_ROW).assertIsFocused()
        }

    @Test
    fun theRowStaysTheSameRowWhileItsStatusChangesUnderThePicker() =
        runComposeUiTest {
            val library = rows()
            onNodeWithContentDescription(ZELDA_ROW).performTouchInput { longClick() }
            waitForIdle()
            onNodeWithContentDescription("Backlog, Own it, not started").performClick()
            waitForIdle()
            assertNotNull(library.calls.firstOrNull { it.startsWith("setStatus 1") }, "the pick reached the library")
            onNodeWithText("Done").performClick()
            waitForIdle()
            onNodeWithContentDescription("Zelda, Backlog, Added Dec 14").assertIsFocused()
        }
}
