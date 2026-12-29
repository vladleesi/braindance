// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation3.runtime.NavKey
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.ListEntry
import dev.vladleesi.braindanceapp.data.library.ListGamesResult
import dev.vladleesi.braindanceapp.data.library.ListHeader
import dev.vladleesi.braindanceapp.data.library.OfflineLibrary
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

private const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val PHANTOM = "00000000-0000-4000-8000-0000000000aa"
private const val TWO_LINES = "First line\nSecond line"

// A text node with nothing to read, which a screen reader would stop on.
private val emptyText =
    SemanticsMatcher("has an empty text") { node ->
        node.config
            .getOrNull(SemanticsProperties.Text)
            .orEmpty()
            .any { it.text.isEmpty() }
    }

/** The list page and the New list dialog (C3-10). */
@OptIn(ExperimentalTestApi::class)
class LibraryListScreenTest {
    private fun summaryWithList(description: String? = TWO_LINES) =
        summary(
            playing = 1,
            lists = listOf(list(LIST_ID, "Co-op nights", 1).copy(description = description)),
        )

    private fun ComposeUiTest.listPage(
        description: String? = TWO_LINES,
        fake: FakeLibraryRepository = fakeLibrary(summaryWithList(description), listOf(game(1, "Zelda"))),
        harness: ScreenHarness = ScreenHarness(),
        pops: () -> Unit = {},
    ): ScreenHarness {
        harness.navigator.navigate(LibraryListRoute(LIST_ID))
        fake.listPage = { request ->
            val header = ListHeader(LIST_ID, "Co-op nights", description, 1)
            LibraryRead.Value(
                ListGamesResult(
                    header,
                    LibraryPage(
                        listOf(
                            ListEntry(
                                1,
                                game(1, "Zelda").standing,
                                game(1, "Zelda").facts,
                                game(1, "Zelda").addedAt,
                                game(1, "Zelda").readSequence,
                            ),
                        ),
                        1,
                        null,
                    ),
                ),
            )
        }
        with(harness) {
            show {
                NavigationBackHandler(
                    rememberNavigationEventState(NavigationEventInfo.None),
                    isBackEnabled = true,
                    onBackCompleted = pops,
                )
                LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, libraryParts(fake))
            }
        }
        waitForIdle()
        return harness
    }

    @Test
    fun theHeaderShowsTheNameTheDescriptionWithItsLineBreaksAndTheEditAction() =
        runComposeUiTest {
            listPage()
            onNode(
                hasText("Co-op nights") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
            ).assertExists()
            onNodeWithText("First line\nSecond line").assertExists()
            onNodeWithContentDescription("Edit list").assertExists()
            onNodeWithContentDescription("Zelda, Playing").assertExists()
        }

    @Test
    fun aListWithoutADescriptionKeepsOneEmptyLineForIt() {
        val toolbarTops =
            listOf("One line", null, "   ").map { description ->
                var toolbarTop = 0f
                runComposeUiTest {
                    listPage(description = description)
                    toolbarTop = onNode(hasContentDescription("Search this page")).getBoundsInRoot().top.value
                    if (description != "One line") {
                        assertEquals(0, onAllNodes(emptyText, useUnmergedTree = true).fetchSemanticsNodes().size)
                    }
                }
                toolbarTop
            }
        assertEquals(toolbarTops[0], toolbarTops[1], "no description takes the space of one line")
        assertEquals(toolbarTops[0], toolbarTops[2], "a blank description is no description")
    }

    @Test
    fun aListThatIsNotInTheOverviewIsNotFoundWithoutEdit() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 1), emptyList())
            ScreenHarness().also { it.navigator.navigate(LibraryListRoute(LIST_ID)) }.let { harness ->
                with(harness) { show { LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, libraryParts(fake)) } }
            }
            waitForIdle()
            assertEquals(2, onAllNodes(hasText("List not found")).fetchSemanticsNodes().size, "the title and the block")
            onNodeWithText("This list is unknown, was deleted, or belongs to another account.").assertExists()
            assertEquals(0, onAllNodes(hasContentDescription("Edit list")).fetchSemanticsNodes().size)
        }

    @Test
    fun editSavesAndAListThatCannotBeSavedSaysSo() =
        runComposeUiTest {
            val fake = fakeLibrary(summaryWithList(), listOf(game(1, "Zelda")))
            listPage(fake = fake)
            onNodeWithContentDescription("Edit list").performClick()
            waitForIdle()
            onNodeWithText("Edit list").assertExists()
            onNodeWithText("Save").performClick()
            waitForIdle()
            assertEquals(1, fake.calls.count { it == "editList $LIST_ID" })
            assertEquals(0, fake.calls.count { it.startsWith("setListPublic") }, "the switch was not touched")
            assertEquals(0, onAllNodes(hasText("Save")).fetchSemanticsNodes().size, "the dialog closed")

            onNodeWithContentDescription("Edit list").performClick()
            waitForIdle()
            fake.setSummary(null)
            waitForIdle()
            onNodeWithText("Save").performClick()
            waitForIdle()
            onNodeWithText("This list can no longer be saved.").assertExists()
            assertEquals(1, fake.calls.count { it == "editList $LIST_ID" }, "nothing was sent the second time")
        }

    @Test
    fun theDeleteConfirmationHasTheTitleFirstCancelBeforeDeleteAndDeletesOnce() =
        runComposeUiTest {
            val fake = fakeLibrary(summaryWithList(), listOf(game(1, "Zelda")))
            val harness = listPage(fake = fake)
            onNodeWithContentDescription("Edit list").performClick()
            waitForIdle()
            onNodeWithText("Delete list").performClick()
            waitForIdle()
            onNodeWithText("Delete “Co-op nights”?").assertExists()
            val cancel = onNodeWithText("Cancel").fetchSemanticsNode().positionInRoot.y
            val delete =
                onAllNodes(hasText("Delete list"))
                    .fetchSemanticsNodes()
                    .last()
                    .positionInRoot.y
            assertEquals(true, cancel < delete, "Cancel is above Delete list")

            onNodeWithText("Delete list").performClick()
            waitForIdle()

            assertEquals(1, fake.calls.count { it == "deleteList $LIST_ID" })
            assertEquals(listOf<NavKey>(BottomBarRoute.LibraryRoute), harness.stack(), "back to the Library")
            assertEquals(LibraryNoticeContent.ListDeleted("Co-op nights"), fake.notice.value?.content)
            assertFalse(fake.notice.value!!.canUndo)
        }

    @Test
    fun cancelAndBackLeaveTheListAlone() =
        runComposeUiTest {
            val fake = fakeLibrary(summaryWithList(), listOf(game(1, "Zelda")))
            val harness = listPage(fake = fake)
            onNodeWithContentDescription("Edit list").performClick()
            waitForIdle()
            onNodeWithText("Delete list").performClick()
            waitForIdle()
            onNodeWithText("Cancel").performClick()
            waitForIdle()
            assertEquals(0, fake.calls.count { it.startsWith("deleteList") })
            assertEquals(2, harness.stack().size)
        }

    @Test
    fun aListGoneWhileADialogIsOpenClosesItAndShowsNotFound() =
        runComposeUiTest {
            val fake = fakeLibrary(summaryWithList(), listOf(game(1, "Zelda")))
            listPage(fake = fake)
            onNodeWithContentDescription("Edit list").performClick()
            waitForIdle()
            onNodeWithText("Save").assertExists()

            fake.setSummary(summary(playing = 1))
            waitForIdle()

            assertEquals(0, onAllNodes(hasText("Save")).fetchSemanticsNodes().size, "the dialog closed")
            onNodeWithText("Back to Library").assertExists()
            assertEquals(0, onAllNodes(hasContentDescription("Edit list")).fetchSemanticsNodes().size)
        }

    @Test
    fun backToLibraryPopsTheListAndShowsTheLibraryTab() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 1), emptyList())
            val harness = ScreenHarness().also { it.navigator.navigate(LibraryListRoute(LIST_ID)) }
            with(harness) { show { LibraryListScreen(LibraryListRoute(LIST_ID), Modifier, libraryParts(fake)) } }
            waitForIdle()
            onNodeWithText("Back to Library").performClick()
            assertEquals(listOf<NavKey>(BottomBarRoute.LibraryRoute), harness.stack())
            assertEquals(BottomBarRoute.LibraryRoute, harness.navigator.state.topLevelRoute)
        }

    @Test
    fun backClosesTheSortMenuThenTheSearchAndOnlyThenLeavesThePage() =
        runComposeUiTest {
            var pops = 0
            val harness = listPage(pops = { pops += 1 })
            onNode(hasContentDescription("Search this page")).performTextInput("zel")
            onNodeWithContentDescription("Sort by, List order").performClick()
            waitForIdle()
            onNodeWithText("Release date").assertExists()

            harness.back.backCompleted()
            waitForIdle()
            assertEquals(0, onAllNodes(hasText("Release date")).fetchSemanticsNodes().size, "menu closed")
            assertEquals(0, pops)

            harness.back.backCompleted()
            waitForIdle()
            assertEquals(
                0,
                onAllNodes(hasContentDescription("Clear search")).fetchSemanticsNodes().size,
                "search cleared",
            )
            assertEquals(0, pops)

            harness.back.backCompleted()
            waitForIdle()
            assertEquals(1, pops, "now the page leaves")
        }

    // The Library's New list dialog

    private class Phantom(
        private val real: FakeLibraryRepository,
    ) : OfflineLibrary by real {
        var created = 0

        override fun createList(
            name: String,
            description: String?,
            isPublic: Boolean,
        ): String {
            created += 1
            return PHANTOM
        }
    }

    private fun ComposeUiTest.typeNewListName(name: String) {
        onNodeWithContentDescription("New list").performClick()
        waitForIdle()
        // The dialog's fields come after the page's own search field.
        val fields = onAllNodes(hasSetTextAction())
        fields[fields.fetchSemanticsNodes().size - 2].performTextInput(name)
    }

    @Test
    fun aNewListThatIsNotInTheOverviewKeepsTheDialogAndNavigatesNowhere() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Zelda")))
            val phantom = Phantom(fake)
            val harness = ScreenHarness()
            with(harness) { show { LibraryScreen(Modifier, libraryParts(phantom)) } }
            waitForIdle()
            typeNewListName("Co-op")
            onNodeWithText("Create list").performClick()
            waitForIdle()

            onNodeWithText("This list can no longer be saved.").assertExists()
            assertEquals(1, phantom.created)
            assertEquals(listOf<NavKey>(BottomBarRoute.LibraryRoute), harness.stack())
        }

    @Test
    fun aNewListInTheOverviewOpensItsPageAndTheDialogIsGone() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Zelda")))
            val harness = ScreenHarness()
            with(harness) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()
            typeNewListName("Co-op")
            onNodeWithText("Create list").performClick()
            waitForIdle()

            assertEquals(1, fake.calls.count { it.startsWith("createList") })
            val stack = harness.stack()
            assertEquals(2, stack.size)
            assertIs<LibraryListRoute>(stack.last())
            assertEquals(0, onAllNodes(hasText("Create list")).fetchSemanticsNodes().size, "the dialog is gone")
        }

    @Test
    fun atTheLimitTheNewListEntryPointsAreDisabledAndTheListsTabSaysWhy() =
        runComposeUiTest {
            val fake =
                fakeLibrary(summary(playing = 1, listCap = 1, lists = listOf(list(LIST_ID, "Co-op", 1))), emptyList())
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()
            onNodeWithContentDescription("New list").assertIsNotEnabled()
            onNodeWithContentDescription("Lists, 1").performClick()
            waitForIdle()
            onNodeWithText("You have 1 lists, the most you can have. Delete one to make another.").assertExists()
        }

    @Test
    fun aDeleteThatIsNotSentDoesNotLeaveThePage() =
        runComposeUiTest {
            val fake = fakeLibrary(summaryWithList(), listOf(game(1, "Zelda")))
            val harness = listPage(fake = fake)
            onNodeWithContentDescription("Edit list").performClick()
            waitForIdle()
            onNodeWithText("Delete list").performClick()
            waitForIdle()
            // The overview is gone, so there is nothing to delete from; the dialog stays, as for an edit.
            fake.setSummary(null)
            waitForIdle()

            onNodeWithText("Delete list").performClick()
            waitForIdle()

            assertEquals(0, fake.calls.count { it.startsWith("deleteList") })
            assertEquals(2, harness.stack().size, "the page stays")
        }
}
