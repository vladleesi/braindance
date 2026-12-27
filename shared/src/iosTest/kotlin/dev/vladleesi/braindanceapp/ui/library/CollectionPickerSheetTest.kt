// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryCaps
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNotice
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val GAME = 7L
private const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-000000000001"

/** The collection picker (C3-9): its rows, what each control sends, its failure line, and its life around the sheet. */
@OptIn(ExperimentalTestApi::class)
class CollectionPickerSheetTest {
    private val target =
        PickerTarget(GAME, "Zelda", null, adult = false, expected = GameStanding.NotInLibrary, opener = null)
    private val caps = LibraryCaps(5000, 50, 500, 5000)

    private fun open(
        standing: GameStanding = GameStanding.NotInLibrary,
        lists: List<PickerList> = listOf(PickerList(list(LIST_ID, "Co-op", 3), ticked = false)),
        canCreate: Boolean = true,
    ) = PickerState.Open(GAME, standing, lists, listsKnown = true, listsFailed = false, canCreate, caps)

    private class Log(
        val events: MutableList<String> = mutableListOf(),
        var createProblem: ListFormProblem? = null,
    ) {
        fun actions() =
            PickerActions(
                onPickStatus = { events += "pick $it" },
                onToggleList = { events += "toggle $it" },
                onCreateList = {
                    events += "create $it"
                    createProblem
                },
                onRemoveFromCollection = { events += "removeCollection" },
                onRemoveFromWishlist = { events += "removeWishlist" },
                onRemoveFromList = { events += "removeFromList $it" },
                onRetry = { events += "retry" },
                onDone = { events += "done" },
                onClose = { events += "close" },
            )
    }

    private fun SemanticsNodeInteraction.role(role: Role) =
        assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, role))

    private fun ComposeUiTest.content(
        state: PickerState,
        log: Log = Log(),
        pickerTarget: PickerTarget = target,
        failure: LibraryNotice? = null,
    ) {
        with(ScreenHarness()) {
            show {
                Box(
                    Modifier.size(400.dp, 1200.dp),
                ) { CollectionPickerContent(pickerTarget, state, failure, log.actions()) }
            }
        }
        waitForIdle()
    }

    @Test
    fun statusRowsAreRadiosWithHintsAndTheGamesStatusIsSelected() =
        runComposeUiTest {
            content(open(GameStanding.InCollection(LibraryStatus.Paused)))
            onNodeWithContentDescription("Paused, On hold for now").role(Role.RadioButton).assertIsSelected()
            for ((name, hint) in listOf(
                "Playing" to "Started, not finished",
                "Completed" to "Finished it",
                "Backlog" to "Own it, not started",
                "Dropped" to "Not going back",
            )) {
                val row = onNodeWithContentDescription("$name, $hint")
                row.role(Role.RadioButton)
                val bounds = row.getBoundsInRoot()
                assertTrue(bounds.bottom - bounds.top >= 47.5.dp, "$name row is ${bounds.bottom - bounds.top}")
            }
        }

    @Test
    fun theStatusPartIsFiveRowsWithNoHeadingHintsListsOrFooter() =
        runComposeUiTest {
            content(
                open(GameStanding.InCollection(LibraryStatus.Paused)),
                pickerTarget = target.copy(part = PickerPart.Status),
            )
            for (name in listOf("Playing", "Completed", "Backlog", "Paused", "Dropped")) {
                onNodeWithContentDescription(name).role(Role.RadioButton)
            }
            assertEquals(0, onAllNodes(hasText("Started, not finished")).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasText("Lists")).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasText("Done")).fetchSemanticsNodes().size)
            assertEquals(0, onAllNodes(hasText("Pick one")).fetchSemanticsNodes().size)
        }

    @Test
    fun aDecisionInTheStatusPartClosesItAndTheStatusAlreadyChosenChangesNothing() =
        runComposeUiTest {
            val log = Log()
            content(
                open(GameStanding.InCollection(LibraryStatus.Paused)),
                log,
                pickerTarget = target.copy(part = PickerPart.Status),
            )
            onNodeWithContentDescription("Completed").performClick()
            onNodeWithContentDescription("Paused").performClick()
            assertEquals(listOf("pick Completed", "done", "done"), log.events)
        }

    @Test
    fun theStatusPartSaysAWishlistedGameMovesIntoTheCollection() =
        runComposeUiTest {
            content(open(GameStanding.OnWishlist), pickerTarget = target.copy(part = PickerPart.Status))
            onNodeWithText("On your wishlist. Picking a status moves it to your collection.").assertExists()
        }

    @Test
    fun theListsPartHasTheListsNewListAndDoneButNoStatuses() =
        runComposeUiTest {
            val log = Log()
            content(open(), log, pickerTarget = target.copy(part = PickerPart.Lists))
            assertEquals(
                0,
                onAllNodes(hasContentDescription("Playing, Started, not finished")).fetchSemanticsNodes().size,
            )
            assertEquals(0, onAllNodes(hasText("Status")).fetchSemanticsNodes().size)
            onNodeWithContentDescription("Co-op, 3 games").role(Role.Checkbox)
            onNodeWithText("New list").assertExists()
            onNodeWithText("Done").performClick()
            assertEquals(listOf("done"), log.events)
        }

    @Test
    fun anUnknownStatusSelectsNone() =
        runComposeUiTest {
            content(open(GameStanding.InCollection(null)))
            val selected =
                onAllNodes(
                    SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton) and
                        SemanticsMatcher.expectValue(SemanticsProperties.Selected, true),
                )
            assertEquals(0, selected.fetchSemanticsNodes().size)
        }

    @Test
    fun listRowsAreCheckboxesNamedWithTheirCount() =
        runComposeUiTest {
            content(open(lists = listOf(PickerList(list(LIST_ID, "Co-op", 3), ticked = true))))
            onNodeWithContentDescription("Co-op, 3 games").role(Role.Checkbox).assertIsOn()
        }

    @Test
    fun everyControlReachesTheViewModel() =
        runComposeUiTest {
            val log = Log()
            content(open(GameStanding.InCollection(LibraryStatus.Playing)), log)
            onNodeWithContentDescription("Completed, Finished it").performClick()
            onNodeWithContentDescription("Co-op, 3 games").performClick()
            onNodeWithText("Remove from collection").performClick()
            onNodeWithText("Done").performClick()
            assertEquals(
                listOf("pick Completed", "toggle $LIST_ID", "removeCollection", "done"),
                log.events,
            )
        }

    @Test
    fun onAListThePickerStartsWithRemovingTheGameFromItBeforeTheListsAreRead() =
        runComposeUiTest {
            val log = Log()
            val fromList = target.copy(fromList = PickerListRef(LIST_ID, "Co-op nights"))
            val waiting =
                PickerState.Open(
                    GAME,
                    GameStanding.InCollection(LibraryStatus.Playing),
                    listOf(PickerList(list(LIST_ID, "Co-op nights", 3), ticked = false)),
                    listsKnown = false,
                    listsFailed = false,
                    canCreateList = true,
                    caps = caps,
                )
            content(waiting, log, fromList)
            val remove = onNodeWithText("Remove from Co-op nights")
            val statuses = onNodeWithContentDescription("Playing, Started, not finished")
            assertTrue(remove.getBoundsInRoot().top < statuses.getBoundsInRoot().top, "it comes first")
            // A tick waits for the read, and the removal does not.
            onNodeWithContentDescription("Co-op nights, 3 games").assertIsNotEnabled().performClick()
            remove.performClick()
            assertEquals(listOf("removeFromList $LIST_ID"), log.events)
        }

    @Test
    fun onAListTheRemovalIsGoneOnceTheListsSayTheGameIsOffIt() =
        runComposeUiTest {
            content(open(), pickerTarget = target.copy(fromList = PickerListRef(LIST_ID, "Co-op")))
            onNodeWithText("Remove from Co-op").assertDoesNotExist()
        }

    @Test
    fun aWishlistedGameShowsTheNoteAndRemoveFromWishlist() =
        runComposeUiTest {
            val log = Log()
            content(open(GameStanding.OnWishlist), log)
            onNodeWithText("On your wishlist. Picking a status moves it to your collection.").assertExists()
            onNodeWithText("Remove from wishlist").performClick()
            assertEquals(listOf("removeWishlist"), log.events)
        }

    @Test
    fun aGameNotInTheLibrarySaysItSavesAsYouGo() =
        runComposeUiTest {
            content(open())
            onNodeWithText("Saved as you go").assertExists()
        }

    @Test
    fun whileLoadingTheStatusesAndRemoveAreDisabledAndTheListsAreSkeletons() =
        runComposeUiTest {
            content(
                PickerState.Loading(GAME),
                pickerTarget = target.copy(expected = GameStanding.InCollection(LibraryStatus.Playing)),
            )
            onNodeWithContentDescription("Playing, Started, not finished").assertIsNotEnabled()
            onNodeWithText("Remove from collection").assertIsNotEnabled()
            onNodeWithContentDescription("Loading").assertExists()
        }

    @Test
    fun aFailedReadOffersTryAgainAndClose() =
        runComposeUiTest {
            val log = Log()
            content(PickerState.Failed(GAME), log)
            onNodeWithText("Your library could not be loaded.").assertExists()
            onNodeWithText("Try again").performClick()
            onNodeWithText("Close").performClick()
            assertEquals(listOf("retry", "close"), log.events)
        }

    @Test
    fun atTheLimitNewListIsReplacedByTheCapCopy() =
        runComposeUiTest {
            content(open(canCreate = false))
            onNodeWithText("You have 50 lists, the most you can have. Delete one to make another.").assertExists()
            assertEquals(0, onAllNodes(hasText("New list")).fetchSemanticsNodes().size)
        }

    @Test
    fun theHeaderIsAHeadingNamedForTheLabelAndTheGame() =
        runComposeUiTest {
            content(open(GameStanding.InCollection(LibraryStatus.Playing)))
            onNode(
                hasContentDescription("In your collection, Zelda") and
                    SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
            ).assertExists()
        }

    @Test
    fun inlineCreateShowsEachProblemInItsOwnWordsAndStaysOpen() =
        runComposeUiTest {
            val log = Log()
            content(open(), log)
            onNodeWithText("New list").performClick()
            waitForIdle()
            for (
            (problem, copy) in
            listOf(
                ListFormProblem.Name to "Use a name of 1 to 60 characters, without line breaks.",
                ListFormProblem.AtLimit to "You have all the lists you can have. Delete one to make another.",
                ListFormProblem.NotAvailable to "This list can no longer be saved.",
            )
            ) {
                log.createProblem = problem
                onNodeWithText("Create list").performClick()
                waitForIdle()
                onNodeWithText(copy).assertExists()
            }
        }

    @Test
    fun aSuccessfulCreateCollapsesTheFieldAndFocusReturnsToNewList() =
        runComposeUiTest {
            val log = Log()
            content(open(), log)
            onNodeWithText("New list").performClick()
            waitForIdle()
            onNodeWithText("List name").assertExists()
            onNodeWithText("Create list").performClick()
            waitForIdle()
            assertEquals(listOf("create "), log.events)
            assertEquals(0, onAllNodes(hasText("Create list")).fetchSemanticsNodes().size, "the field is gone")
            onNodeWithText("New list").assertIsFocused()
        }

    // The sheet around it, with the real view model over a fake library.

    private fun ComposeUiTest.host(
        fake: FakeLibraryRepository,
        opener: FocusRequester? = null,
    ): Pair<MutableState<PickerTarget?>, CollectionPickerViewModel> {
        val shown =
            mutableStateOf<PickerTarget?>(PickerTarget(GAME, "Zelda", null, false, GameStanding.NotInLibrary, opener))
        val viewModel = CollectionPickerViewModel(fake)
        with(ScreenHarness()) {
            show {
                Box {
                    if (opener != null) {
                        Box(
                            Modifier
                                .size(20.dp)
                                .focusRequester(opener)
                                .focusable()
                                .testTag("opener"),
                        )
                    }
                    var current by remember { shown }
                    CollectionPicker(current, viewModel, fake) { current = null }
                }
            }
        }
        waitForIdle()
        return shown to viewModel
    }

    @Test
    fun theSheetIsNamedForTheGameAndNoNodeIsCalledBottomSheet() =
        runComposeUiTest {
            host(fakeLibrary())
            val named = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Add Zelda to your collection")
            assertEquals(1, onAllNodes(named).fetchSemanticsNodes().size)
            val material = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Bottom Sheet")
            assertEquals(0, onAllNodes(material).fetchSemanticsNodes().size)
        }

    @Test
    fun doneHidesTheSheetClosesTheViewModelAndGivesFocusBackToTheOpener() =
        runComposeUiTest {
            val opener = FocusRequester()
            val (shown, viewModel) = host(fakeLibrary(), opener)
            onNodeWithText("Done").performClick()
            waitUntil(timeoutMillis = 5_000) { shown.value == null }
            waitForIdle()
            assertEquals(PickerState.Closed, viewModel.state.value)
            onNodeWithTag("opener").assertIsFocused()
        }

    @Test
    fun aFailureThatArrivesWhileOpenShowsInsideAndIsDismissedOnceOnClose() =
        runComposeUiTest {
            val fake = fakeLibrary()
            fake.postNotice(LibraryNoticeContent.Failed(LibraryFailure.Network))
            val (shown, _) = host(fake)
            assertEquals(
                0,
                onAllNodes(hasText("Couldn't save", substring = true)).fetchSemanticsNodes().size,
                "the old one is the toast's",
            )

            fake.postNotice(LibraryNoticeContent.AddedToStatus(LibraryStatus.Playing))
            waitForIdle()
            assertEquals(0, onAllNodes(hasText("Couldn't save", substring = true)).fetchSemanticsNodes().size)

            fake.postNotice(LibraryNoticeContent.Failed(LibraryFailure.ListFull("Co-op", 200)))
            waitForIdle()
            onNodeWithText("Co-op is full (200 games).").assertExists()
            val failedId = fake.notice.value!!.id

            onNodeWithText("Done").performClick()
            waitUntil(timeoutMillis = 5_000) { shown.value == null }
            assertEquals(1, fake.calls.count { it == "dismiss $failedId" })
        }

    @Test
    fun aSuccessNoticeIsLeftForTheToastAndTheFailureLineGoesWhenOneFollows() =
        runComposeUiTest {
            val fake = fakeLibrary()
            val (shown, _) = host(fake)
            fake.postNotice(LibraryNoticeContent.Failed(LibraryFailure.Network))
            waitForIdle()
            onNodeWithText("Couldn't save. Check your connection and try again.").assertExists()
            fake.postNotice(LibraryNoticeContent.AddedToStatus(LibraryStatus.Backlog))
            waitForIdle()
            assertEquals(0, onAllNodes(hasText("Couldn't save", substring = true)).fetchSemanticsNodes().size)
            val successId = fake.notice.value!!.id
            onNodeWithText("Done").performClick()
            waitUntil(timeoutMillis = 5_000) { shown.value == null }
            assertEquals(0, fake.calls.count { it == "dismiss $successId" }, "a success is not dismissed by the picker")
        }

    @Test
    fun theAccountLeavingClosesTheSheetAndClearsTheTarget() =
        runComposeUiTest {
            val fake = fakeLibrary()
            val (shown, viewModel) = host(fake)
            fake.endSession(AuthState.SignedOut)
            waitUntil(timeoutMillis = 5_000) { shown.value == null }
            assertNull(shown.value)
            assertEquals(PickerState.Closed, viewModel.state.value)
        }
}
