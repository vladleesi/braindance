// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.data.games.Platform
import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.GameRecord
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.data.library.LogRead
import dev.vladleesi.braindanceapp.data.library.LogSave
import dev.vladleesi.braindanceapp.data.library.LogSummary
import dev.vladleesi.braindanceapp.ui.components.LocalModalCover
import dev.vladleesi.braindanceapp.ui.components.ModalCover
import dev.vladleesi.braindanceapp.ui.game.GameDetails
import dev.vladleesi.braindanceapp.ui.game.GameDetailsState
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val GAME = 7L
private const val PHONE_WIDTH = 390
private const val WIDE_WIDTH = 900
private const val WINDOW_HEIGHT = 800
private const val PLACE_TAG = "log-line-room"
private const val QUICK_SWIPE_MILLIS = 60L
private const val SLOW_SWIPE_MILLIS = 600L

/**
 * The line of a game's log and its editor, over the real view model: what a press shows, what Save sends, what stops
 * it, and what closing asks.
 */
@OptIn(ExperimentalTestApi::class)
class GameLogEditorTest {
    private val game =
        MutableStateFlow<LogGame?>(
            LogGame(
                id = GAME,
                name = "Control",
                coverUrl = "",
                platforms = listOf(Platform(6, "PC (Microsoft Windows)"), Platform(167, "PlayStation 5")),
                editions = emptyList(),
                shownEdition = null,
                mainStoryHours = 12,
            ),
        )
    private val logs =
        FakeGameLogs(
            GameLog(version = 4, status = LibraryStatus.Playing, rating = "like", hours = 12.0, platformId = 6),
        )
    private val repository = FakeLibraryRepository()
    private val saved = LogSavedNotice()
    private val cover = ModalCover()
    private val model = GameLogViewModel(game, logs, repository) { LocalDate(2026, 12, 30) }
    private val loaded =
        GameDetailsState.Success(
            GameDetails(
                id = GAME.toInt(),
                name = "Control",
                summary = "",
                storyline = "",
                coverImageUrl = "",
                backdrop = null,
                releaseDate = null,
                platforms = emptyList(),
                stores = emptyList(),
                genres = emptyList(),
            ),
        )
    private val details = MutableStateFlow<GameDetailsState>(loaded)

    private fun record(log: LogSummary) =
        repository.setGames(
            mapOf(GAME to GameRecord(GameStanding.InCollection(LibraryStatus.Playing), emptySet(), log)),
        )

    private fun ComposeUiTest.page(
        width: Int = PHONE_WIDTH,
        log: LogSummary = LogSummary("like", 12.0, 6),
    ) {
        record(log)
        setContent {
            val window =
                remember {
                    object : WindowInfo {
                        override val isWindowFocused = true
                        override val containerSize = IntSize(width, WINDOW_HEIGHT)
                    }
                }
            CompositionLocalProvider(
                LocalWindowInfo provides window,
                androidx.compose.ui.platform.LocalDensity provides Density(1f),
                LocalModalCover provides cover,
                LocalLogSavedNotice provides saved,
            ) {
                BraindanceTheme {
                    val controller = remember { GameLogController(model, details) }
                    val fallback = remember { FocusRequester() }
                    Column {
                        Box(Modifier.size(1.dp).focusRequester(fallback))
                        Box(Modifier.testTag(PLACE_TAG)) { GameLogSection(controller, collected = true) }
                    }
                    GameLogEditorHost(controller, fallback)
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.open() {
        onNodeWithContentDescription("Liked", substring = true).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.press(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.shows(text: String) = onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.isOpen() = shows("Save") || shows("Discard your changes?")

    @Test
    fun theLineSumsUpTheLogAndOpensTheEditorWithEveryField() =
        runComposeUiTest {
            page()
            onNodeWithContentDescription("Liked \u00B7 12 h. Edit your log").assertExists()

            open()

            listOf("Save", "Cancel", "Remove from collection", "Control").forEach { onNodeWithText(it).assertExists() }
            onNodeWithText("Liked").assertIsOn()
            onNodeWithText("Loved it").assertIsOff()
            listOf("Status: Playing", "Your copy: Not set", "Played on: PC (Microsoft Windows)").forEach {
                onNodeWithContentDescription(it).assertExists()
            }
            listOf("Started: Not set", "Finished: Not set", "100%: every achievement earned").forEach {
                onNodeWithContentDescription(it).assertExists()
            }
            onNodeWithContentDescription("Time played, hours").assertExists()
            onNodeWithContentDescription("Notes. Only you can see this").assertExists()
            onNodeWithText("Main story is about 12 h").assertExists()
        }

    @Test
    fun saveSendsOnlyWhatWasTouchedAndSaysSaved() =
        runComposeUiTest {
            page()
            open()
            press("Loved it")
            onNodeWithContentDescription("Notes. Only you can see this").performScrollTo().performTextInput("Great")
            waitForIdle()

            press("Save")

            val change = logs.saves.single()
            assertEquals(JsonPrimitive("love"), change.rating)
            assertEquals(JsonPrimitive("Great"), change.notes)
            assertEquals(null, change.status)
            assertEquals(null, change.hours)
            assertEquals(null, change.startedOn)
            assertFalse(isOpen(), "the editor closed")
            assertTrue(saved.isWaiting, "the app is asked to say Saved")
        }

    @Test
    fun aChoiceComesFromASheetOnAPhoneAndTheAchievementWordFollowsThePlatform() =
        runComposeUiTest {
            page()
            open()

            onNodeWithContentDescription("Played on: PC (Microsoft Windows)").performScrollTo().performClick()
            waitForIdle()
            onNodeWithText("PC (Microsoft Windows)").assertIsSelected()
            press("PlayStation 5")

            onNodeWithContentDescription("Played on: PlayStation 5").assertExists()
            onNodeWithContentDescription("Platinum: every trophy earned").assertExists()
        }

    @Test
    fun cancelWithChangesAsksAndKeepEditingKeepsThem() =
        runComposeUiTest {
            page()
            open()
            press("Loved it")

            press("Cancel")

            onNodeWithText("Discard your changes?").assertExists()
            onNodeWithText("Keep editing").assertIsFocused()
            press("Keep editing")
            onNodeWithText("Loved it").assertIsOn()

            press("Cancel")
            press("Discard")
            assertFalse(isOpen())
            assertTrue(logs.saves.isEmpty())
            assertFalse(saved.isWaiting)
        }

    @Test
    fun cancelWithoutChangesCloses() =
        runComposeUiTest {
            page(WIDE_WIDTH)
            open()

            press("Cancel")

            assertFalse(isOpen())
        }

    @Test
    fun aFinishBeforeTheStartStopsTheSaveAtTheFinishDate() =
        runComposeUiTest {
            page()
            open()
            model.setStartedOn("2026-05-02")
            model.setFinishedOn("2026-05-01")
            waitForIdle()

            press("Save")

            onNodeWithText("The finish date is before the start date.").assertExists()
            onNodeWithContentDescription("Finished: May 1, 2026").assertIsFocused()
            assertTrue(logs.saves.isEmpty())
        }

    @Test
    fun hoursThatAreNoNumberStopTheSaveAtTheHours() =
        runComposeUiTest {
            page()
            open()
            onNodeWithContentDescription("Time played, hours").performScrollTo().performTextReplacement("soon")
            waitForIdle()

            press("Save")

            onNodeWithText("Enter hours as a number up to 99999.9, such as 12 or 12.5.").assertExists()
            onNodeWithContentDescription("Time played, hours").assertIsFocused()
            assertTrue(logs.saves.isEmpty())
        }

    @Test
    fun aDateCanBeTakenBack() =
        runComposeUiTest {
            logs.stored = logs.stored.copy(startedOn = "2026-03-01")
            page()
            open()

            onNodeWithContentDescription("Clear the start date").performScrollTo().performClick()
            waitForIdle()
            onNodeWithContentDescription("Started: Not set").assertExists()
            press("Save")

            assertEquals(
                "null",
                logs.saves
                    .single()
                    .startedOn
                    .toString(),
            )
        }

    @Test
    fun aChangeMadeElsewhereIsSaidAndWhatWasTypedStays() =
        runComposeUiTest {
            page()
            open()
            onNodeWithContentDescription("Notes. Only you can see this").performScrollTo().performTextInput("Mine")
            waitForIdle()
            logs.saveAnswer = LogSave.Failed(LogProblem.ChangedElsewhere)

            press("Save")

            onNodeWithText("This game changed on another device. Check the fields and save again.").assertExists()
            onNodeWithText("Mine").assertExists()
            onNodeWithText("Save").assertExists()
        }

    @Test
    fun aGameThatLeftTheCollectionKeepsTheNotesToCopyAndOffersOnlyClose() =
        runComposeUiTest {
            page()
            open()
            onNodeWithContentDescription("Notes. Only you can see this").performScrollTo().performTextInput("Mine")
            waitForIdle()
            logs.saveAnswer = LogSave.Failed(LogProblem.Unavailable)
            logs.readAnswer = { LogRead.Gone }

            press("Save")

            onNodeWithText("This game is no longer in your collection.", substring = true).assertExists()
            onNodeWithText("Mine").assertExists()
            onNodeWithText("Save").assertDoesNotExist()
            onNodeWithText("Remove from collection").assertDoesNotExist()
        }

    @Test
    fun aLogThatCannotBeReadOffersToTryAgain() =
        runComposeUiTest {
            logs.readAnswer = { LogRead.Failed(LogProblem.Unavailable) }
            page()
            open()
            onNodeWithText("Couldn't load your log.").assertExists()
            logs.readAnswer = { LogRead.Found(it) }

            press("Try again")

            onNodeWithText("Save").assertExists()
        }

    @Test
    fun removeTakesTheGameOutAndAsksFirstAfterChanges() =
        runComposeUiTest {
            page()
            open()
            press("Loved it")

            press("Remove from collection")

            onNodeWithText("Remove this game from your collection?").assertExists()
            assertTrue(repository.calls.none { it.startsWith("removeFromCollection") })
            press("Remove")
            assertEquals(1, repository.calls.count { it.startsWith("removeFromCollection") })
        }

    @Test
    fun aSwipeWithChangesLeavesTheSheetAsItIs() =
        runComposeUiTest {
            page()
            open()
            press("Loved it")

            listOf(QUICK_SWIPE_MILLIS, SLOW_SWIPE_MILLIS).forEach { millis ->
                onNodeWithText("Control").performTouchInput {
                    swipeDown(startY = 0f, endY = WINDOW_HEIGHT.toFloat(), durationMillis = millis)
                }
                waitForIdle()

                assertFalse(shows("Discard your changes?"), "a swipe of $millis ms asked")
                onNodeWithText("Mixed").assertIsDisplayed().performClick()
                waitForIdle()
                onNodeWithText("Mixed").assertIsOn()
                press("Loved it")
            }
        }

    @Test
    fun theScrimAsksOnceThereAreChangesAndKeepEditingReturnsToThem() =
        runComposeUiTest {
            page()
            open()
            press("Loved it")

            onNodeWithContentDescription("Close sheet").performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()
            onNodeWithText("Discard your changes?").assertIsDisplayed()

            press("Keep editing")

            assertFalse(shows("Discard your changes?"), "the question went")
            onNodeWithText("Loved it").assertIsOn()
            press("Save")
            assertEquals(JsonPrimitive("love"), logs.saves.single().rating)
        }

    @Test
    fun aSwipeDownWithoutChangesCloses() =
        runComposeUiTest {
            page()
            open()

            onNodeWithText("Control").performTouchInput { swipeDown(startY = 0f, endY = WINDOW_HEIGHT.toFloat()) }
            waitForIdle()

            assertFalse(isOpen())
        }

    @Test
    fun theLineKeepsItsHeightWhileTheDetailsOrAnotherReleaseLoad() =
        runComposeUiTest {
            page()
            val shown = onNodeWithTag(PLACE_TAG).getUnclippedBoundsInRoot().height
            val known = game.value

            listOf(GameDetailsState.Loading(), loaded.copy(isSwitchingVersion = true)).forEach { onTheWay ->
                details.value = onTheWay
                game.value = null
                waitForIdle()

                onNode(hasContentDescription("Edit your log", substring = true)).assertDoesNotExist()
                onNodeWithTag(PLACE_TAG).assertHeightIsEqualTo(shown)

                details.value = loaded
                game.value = known
                waitForIdle()
            }
        }

    @Test
    fun aFailedPageHasNoLineAndTryAgainBringsItWithWhatIsSavedHere() =
        runComposeUiTest {
            val known = game.value
            details.value = GameDetailsState.Error(DataError.Network)
            game.value = null
            page()
            onNode(hasContentDescription("Edit your log", substring = true)).assertDoesNotExist()
            onNodeWithTag(PLACE_TAG).assertHeightIsEqualTo(0.dp)

            // Saved on this device while the page had failed, as from another screen. It may not be sent yet.
            record(LogSummary("love", 30.0, 6))
            details.value = GameDetailsState.Loading()
            waitForIdle()
            details.value = loaded
            game.value = known
            waitForIdle()

            onNodeWithContentDescription("Loved it \u00B7 30 h. Edit your log").assertExists()
        }

    @Test
    fun detailsThatFailUnderTheOpenEditorLeaveItAndWhatWasTyped() =
        runComposeUiTest {
            page()
            open()
            onNodeWithContentDescription("Notes. Only you can see this").performScrollTo().performTextInput("Great")
            waitForIdle()

            details.value = GameDetailsState.Error(DataError.Network)
            game.value = null
            waitForIdle()

            assertTrue(isOpen(), "the editor stays")
            onNodeWithText("Great").assertExists()
            press("Save")
            assertEquals(JsonPrimitive("Great"), logs.saves.single().notes)
        }
}
