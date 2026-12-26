// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.vladleesi.braindanceapp.data.library.LostChanges
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The dialog that says what a session's end left behind (C2-9, C5-19): the count, or, when nobody could count, a text
 * without a number, and nothing else.
 */
@OptIn(ExperimentalTestApi::class)
class LostChangesDialogTest {
    private val dispatcher = NavigationEventDispatcher()
    private val back = DirectNavigationEventInput().also(dispatcher::addInput)
    private var closes = 0

    private fun ComposeUiTest.show(count: Int) = show(LostChanges(count = count))

    private fun ComposeUiTest.show(lost: LostChanges) {
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher = dispatcher
            }
        setContent {
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                BraindanceTheme { LostChangesDialog(lost = lost, onClose = { closes++ }) }
            }
        }
    }

    private fun ComposeUiTest.allText(): Set<String> =
        onAllNodes(hasText("", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .flatMap { node ->
                if (SemanticsProperties.Text in node.config) {
                    node.config[SemanticsProperties.Text].map { line -> line.text }
                } else {
                    emptyList()
                }
            }.toSet()

    @Test
    fun showsTheCountAndCloses() =
        runComposeUiTest {
            show(3)

            onNodeWithText("Signed out").assertIsDisplayed()
            onNodeWithText("Your session ended, so 3 library changes made on this device weren't saved.")
                .assertIsDisplayed()
            onNodeWithText("Close").performClick()

            assertEquals(1, closes)
        }

    @Test
    fun oneChangeUsesTheSingular() =
        runComposeUiTest {
            show(1)

            onNodeWithText("Your session ended, so 1 library change made on this device wasn't saved.")
                .assertIsDisplayed()
        }

    @Test
    fun holdsTheTitleTheCountAndTheCloseButtonAndNothingElse() =
        runComposeUiTest {
            show(3)

            assertEquals(
                setOf(
                    "Signed out",
                    "Your session ended, so 3 library changes made on this device weren't saved.",
                    "Close",
                ),
                allText(),
                "no title of a game, no name of a list",
            )
        }

    private val uncountedBody =
        "Your session ended, and library changes made on this device couldn't be checked. " +
            "Any that hadn't reached your account weren't saved."

    @Test
    fun anUncountedLossSaysSoWithoutANumber() =
        runComposeUiTest {
            show(LostChanges(uncounted = true))

            onNodeWithText("Signed out").assertIsDisplayed()
            onNodeWithText(uncountedBody).assertIsDisplayed()
            assertEquals(setOf("Signed out", uncountedBody, "Close"), allText())
            assertEquals(emptyList(), allText().filter { text -> text.any(Char::isDigit) }, "no number anywhere")
        }

    @Test
    fun aCountedAndAnUncountedLossTogetherShowTheTextWithoutANumber() =
        runComposeUiTest {
            show(LostChanges(count = 4, uncounted = true))

            assertEquals(setOf("Signed out", uncountedBody, "Close"), allText(), "a number would understate the loss")
        }

    @Test
    fun anUnreadableCopyAloneHasATitleOfItsOwn() =
        runComposeUiTest {
            show(LostChanges(unreadable = true))

            assertEquals(
                setOf(
                    "Library changes not saved",
                    "The library on this device couldn't be read. " +
                        "Any changes made here that hadn't reached your account weren't saved.",
                    "Close",
                ),
                allText(),
            )
        }

    @Test
    fun anUnreadableCopyAfterACountedLossShowsTheCountedText() =
        runComposeUiTest {
            show(LostChanges(count = 2, unreadable = true))

            assertEquals(
                setOf(
                    "Signed out",
                    "Your session ended, so 2 library changes made on this device weren't saved.",
                    "Close",
                ),
                allText(),
            )
        }

    @Test
    fun anUncountedLossBackCloses() =
        runComposeUiTest {
            show(LostChanges(uncounted = true))

            back.backCompleted()
            waitForIdle()

            assertEquals(1, closes)
        }

    @Test
    fun backCloses() =
        runComposeUiTest {
            show(2)

            back.backCompleted()
            waitForIdle()

            assertEquals(1, closes)
        }
}
