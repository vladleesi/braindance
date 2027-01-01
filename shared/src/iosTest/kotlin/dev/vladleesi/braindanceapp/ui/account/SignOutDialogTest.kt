// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.account

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The dialogs the account page shows before it signs out with changes on the device (C2-15): their copy for one and for
 * several changes, their buttons, and what Back and a tap outside do.
 */
@OptIn(ExperimentalTestApi::class)
class SignOutDialogTest {
    private val dispatcher = NavigationEventDispatcher()
    private val back = DirectNavigationEventInput().also(dispatcher::addInput)
    private var tryAgains = 0
    private var anyways = 0
    private var cancels = 0

    private fun ComposeUiTest.show(
        gate: SignOutGate,
        fontScale: Float? = null,
    ) {
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher = dispatcher
            }
        setContent {
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                BraindanceTheme {
                    WithFontScale(fontScale) {
                        SignOutGateDialog(
                            gate = gate,
                            onTryAgain = { tryAgains++ },
                            onSignOutAnyway = { anyways++ },
                            onCancel = { cancels++ },
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun WithFontScale(
        fontScale: Float?,
        content: @Composable () -> Unit,
    ) {
        if (fontScale == null) {
            content()
        } else {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale), content = content)
        }
    }

    private fun ComposeUiTest.texts(): List<String> =
        onAllNodes(hasText("", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .flatMap { node ->
                if (SemanticsProperties.Text in node.config) {
                    node.config[SemanticsProperties.Text].map { line -> line.text }
                } else {
                    emptyList()
                }
            }

    @Test
    fun savingSaysHowManyChangesAreBeingSentForOneAndForSeveral() =
        runComposeUiTest {
            show(SignOutGate.Saving(1, everywhere = false))
            onNodeWithText("Saving your library").assertIsDisplayed()
            onNodeWithText("Sending 1 change from this device before you sign out.").assertIsDisplayed()
            onNodeWithText("Saving…").assertIsDisplayed()
            onNodeWithText("Cancel").assertIsDisplayed()
            assertEquals(
                0,
                onAllNodesWithText("Sign out anyway").fetchSemanticsNodes().size,
                "not offered while saving",
            )
        }

    @Test
    fun savingWithSeveralChangesUsesThePlural() =
        runComposeUiTest {
            show(SignOutGate.Saving(3, everywhere = false))

            onNodeWithText("Sending 3 changes from this device before you sign out.").assertIsDisplayed()
        }

    @Test
    fun notSavedSaysWhatIsLostForOneAndForSeveral() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(1, LibraryFailure.Network, everywhere = false))
            onNodeWithText("Changes not saved yet").assertIsDisplayed()
            onNodeWithText(
                "1 library change on this device hasn't reached your account. If you sign out now, it's lost.",
            ).assertIsDisplayed()
        }

    @Test
    fun notSavedWithSeveralChangesUsesThePlural() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(3, LibraryFailure.Network, everywhere = false))

            onNodeWithText(
                "3 library changes on this device haven't reached your account. If you sign out now, they're lost.",
            ).assertIsDisplayed()
        }

    @Test
    fun reasonCopyPerFailure() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false))
            onNodeWithText("Check your connection and try again.").assertIsDisplayed()
        }

    @Test
    fun aRateLimitedFailureAsksToWaitAMoment() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(2, LibraryFailure.TooManyRequests, everywhere = false))
            onNodeWithText("Too many changes at once. Try again in a moment.").assertIsDisplayed()
        }

    @Test
    fun anUnavailableOrOtherFailureSaysItCouldNotSaveNow() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(2, LibraryFailure.Unavailable, everywhere = false))
            onNodeWithText("Couldn't save right now. Try again in a moment.").assertIsDisplayed()
        }

    @Test
    fun uncheckedSaysTheChangesCouldNotBeChecked() =
        runComposeUiTest {
            show(SignOutGate.Unchecked(everywhere = false))

            onNodeWithText("Changes not checked").assertIsDisplayed()
            onNodeWithText(
                "Library changes on this device couldn't be checked. If you sign out now, any that haven't reached " +
                    "your account are lost.",
            ).assertIsDisplayed()
            assertEquals(0, onAllNodesWithText("Saving…").fetchSemanticsNodes().size, "no reason before a retry")
            onNodeWithText("Try again").assertIsDisplayed()
            onNodeWithText("Sign out anyway").assertIsDisplayed()
        }

    @Test
    fun aRefusedChangeIsSaidBesideTheCountOfWhatStillWaits() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(1, LibraryFailure.ChangeNotSaved, everywhere = false))

            listOf(
                "Changes not saved yet",
                "1 library change on this device hasn't reached your account. If you sign out now, it's lost.",
                "Not all library changes made on this device could be saved to your account.",
                "Couldn't save right now. Try again in a moment.",
                "Try again",
                "Sign out anyway",
                "Cancel",
            ).forEach { onNodeWithText(it).assertIsDisplayed() }
        }

    @Test
    fun aRefusedChangeIsSaidWithNothingToTryAgain() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(0, LibraryFailure.Other, everywhere = false))

            onNodeWithText("Library changes not saved").assertIsDisplayed()
            onNodeWithText(
                "Not all library changes made on this device could be saved to your account.",
            ).assertIsDisplayed()
            assertEquals(0, onAllNodesWithText("Try again").fetchSemanticsNodes().size)
            listOf("Sign out", "Cancel").forEach { onNodeWithText(it).assertHeightIsAtLeast(44.dp) }
            onNodeWithText("Sign out").performClick()
            onNodeWithText("Cancel").performClick()

            assertEquals(listOf(0, 1, 1), listOf(tryAgains, anyways, cancels))
        }

    @Test
    fun theTitleIsTheFirstHeadingAndTheCardIsNamedByIt() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false))

            val title = onNodeWithText("Changes not saved yet")
            title.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            val pane = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)).fetchSemanticsNodes()
            assertEquals(listOf("Changes not saved yet"), pane.map { it.config[SemanticsProperties.PaneTitle] })
            // The first thing a screen reader meets is the title: nothing that reads earlier sits above it.
            val reading = texts()
            assertEquals("Changes not saved yet", reading.first { it.isNotBlank() })
        }

    @Test
    fun notSavedHasOneDangerButtonAndEveryButtonIsAtLeast44DpTall() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false))

            assertEquals(1, onAllNodesWithText("Sign out anyway").fetchSemanticsNodes().size)
            listOf("Try again", "Sign out anyway", "Cancel").forEach { label ->
                onNodeWithText(label).assertHeightIsAtLeast(44.dp)
            }
        }

    @Test
    fun theDialogIsOneModalLayerAndATapOutsideIsInert() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false))

            val dialogs = onAllNodes(isDialog()).fetchSemanticsNodes()
            assertEquals(1, dialogs.size)
            onNode(isDialog()).performTouchInput { click(Offset(1f, 1f)) }
            waitForIdle()

            assertEquals(0, cancels, "a tap outside the card does not answer the question")
            assertEquals(0, tryAgains + anyways)
        }

    @Test
    fun backIsCancel() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false))

            back.backCompleted()
            waitForIdle()

            assertEquals(1, cancels)
            assertEquals(0, anyways)
        }

    @Test
    fun backWhileSavingIsCancelToo() =
        runComposeUiTest {
            show(SignOutGate.Saving(2, everywhere = false))

            back.backCompleted()
            waitForIdle()

            assertEquals(1, cancels)
        }

    @Test
    fun theButtonsReachTheirCallbacks() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false))

            onNodeWithText("Try again").performClick()
            onNodeWithText("Sign out anyway").performClick()
            onNodeWithText("Cancel").performClick()

            assertEquals(listOf(1, 1, 1), listOf(tryAgains, anyways, cancels))
        }

    @Test
    fun retryingDisablesSignOutAnywayAndIgnoresTryAgain() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false, retrying = true))

            onNodeWithText("Sign out anyway").assertIsNotEnabled()
            onNodeWithText("Cancel").assertIsEnabled()
            onNodeWithText("Try again").performClick()
            onNodeWithText("Sign out anyway").performClick()
            assertEquals(0, tryAgains, "Try again ignores taps while it loads")
            assertEquals(0, anyways)
            assertTrue(onAllNodesWithText("Saving…").fetchSemanticsNodes().isNotEmpty(), "the reason reads Saving…")
            assertEquals(0, onAllNodesWithText("Check your connection and try again.").fetchSemanticsNodes().size)
            onNodeWithText("Cancel").performClick()
            assertEquals(1, cancels)
        }

    @Test
    fun largeTextScrollsTheBodyAndKeepsTheButtons() =
        runComposeUiTest {
            show(SignOutGate.NotSaved(3, LibraryFailure.Network, everywhere = false), fontScale = 2f)

            onNode(hasScrollAction()).assertExists()
            onNodeWithText("Cancel").assertIsDisplayed()
        }

    @Test
    fun theReasonIsAnnouncedOnlyFromTheFirstTryAgainOnAndSavingIsNever() =
        runComposeUiTest {
            val gate = mutableStateOf<SignOutGate>(SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false))
            val owner =
                object : NavigationEventDispatcherOwner {
                    override val navigationEventDispatcher = dispatcher
                }
            setContent {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    BraindanceTheme { SignOutGateDialog(gate.value, {}, {}, {}) }
                }
            }

            fun liveRegionOf(text: String) =
                onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().liveRegion()

            assertEquals(null, liveRegionOf("Check your connection and try again."), "the dialog's own reading says it")

            gate.value = SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false, retrying = true)
            waitForIdle()
            assertEquals(LiveRegionMode.Polite, liveRegionOf("Saving…"))

            gate.value = SignOutGate.NotSaved(2, LibraryFailure.Unavailable, everywhere = false)
            waitForIdle()
            assertEquals(
                LiveRegionMode.Polite,
                liveRegionOf("Couldn't save right now. Try again in a moment."),
                "the new reason after a try is announced",
            )
        }

    @Test
    fun aFailedTryAgainFromUncheckedSaysItCouldNotSaveAndIsAnnounced() =
        runComposeUiTest {
            val gate = mutableStateOf<SignOutGate>(SignOutGate.Unchecked(everywhere = false))
            val owner =
                object : NavigationEventDispatcherOwner {
                    override val navigationEventDispatcher = dispatcher
                }
            setContent {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    BraindanceTheme { SignOutGateDialog(gate.value, {}, {}, {}) }
                }
            }
            val reason = "Couldn't save right now. Try again in a moment."
            assertEquals(0, onAllNodesWithText(reason).fetchSemanticsNodes().size, "no reason before a try")

            gate.value = SignOutGate.Unchecked(everywhere = false, retrying = true)
            waitForIdle()
            val saving = onNodeWithText("Saving…", useUnmergedTree = true).fetchSemanticsNode()
            assertEquals(LiveRegionMode.Polite, saving.liveRegion())

            gate.value = SignOutGate.Unchecked(everywhere = false, retrying = false)
            waitForIdle()
            val failed = onNodeWithText(reason, useUnmergedTree = true).fetchSemanticsNode()
            assertEquals(LiveRegionMode.Polite, failed.liveRegion(), "the new reason is announced as after any try")
        }

    @Test
    fun theSavingStatusIsPlainTextNotALiveRegion() =
        runComposeUiTest {
            show(SignOutGate.Saving(2, everywhere = false))

            val live = onNodeWithText("Saving…", useUnmergedTree = true).fetchSemanticsNode().liveRegion()
            assertEquals(null, live, "an iOS live region would be read over the title as the dialog opens")
        }

    /** The live region of the node or of the nearest parent that sets one: the reason line sets it on its row. */
    private fun SemanticsNode.liveRegion(): LiveRegionMode? =
        generateSequence(this) { node -> node.parent }
            .firstOrNull { node -> SemanticsProperties.LiveRegion in node.config }
            ?.config
            ?.get(SemanticsProperties.LiveRegion)
}
