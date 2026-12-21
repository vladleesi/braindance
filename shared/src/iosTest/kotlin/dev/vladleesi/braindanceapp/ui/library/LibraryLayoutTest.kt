// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryCaps
import dev.vladleesi.braindanceapp.ui.components.library.CollectionPickerContent
import dev.vladleesi.braindanceapp.ui.components.library.LibraryTab
import dev.vladleesi.braindanceapp.ui.components.library.LibraryTabs
import dev.vladleesi.braindanceapp.ui.components.library.PickerActions
import dev.vladleesi.braindanceapp.ui.components.library.PickerTarget
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import dev.vladleesi.braindanceapp.ui.viewmodels.PickerList
import dev.vladleesi.braindanceapp.ui.viewmodels.PickerState
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class Size(
    val width: Dp,
    val height: Dp,
    val fontScale: Float,
)

/**
 * The Library at the sizes people hold it at (C3-16, pitfall 19): nothing is cut off at the sides, and everything is
 * reachable by scrolling. The tabs may scroll sideways, as designed.
 */
@OptIn(ExperimentalTestApi::class)
class LibraryLayoutTest {
    private val sizes =
        listOf(
            Size(320.dp, 568.dp, 2f),
            Size(360.dp, 640.dp, 1f),
            Size(640.dp, 360.dp, 1f),
            Size(840.dp, 800.dp, 1f),
        )

    private fun ComposeUiTest.inSize(
        size: Size,
        content: @Composable () -> Unit,
    ) {
        with(ScreenHarness()) {
            show {
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density, size.fontScale)) {
                    Box(Modifier.requiredSize(size.width, size.height).testTag("frame")) { content() }
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.assertNothingClippedSideways(
        size: Size,
        ignoring: Set<String> = emptySet(),
    ) {
        val frame = onNodeWithTag("frame").fetchSemanticsNode().boundsInRoot
        val tolerance = 1f
        for (node in onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
            val bounds = node.boundsInRoot
            if (bounds.width <= 0f) continue
            val label = node.config.toString()
            if (ignoring.any { label.contains(it) }) continue
            assertTrue(
                bounds.left >= frame.left - tolerance && bounds.right <= frame.right + tolerance,
                "$label spills sideways at ${size.width}x${size.height}: $bounds in $frame",
            )
        }
    }

    @Test
    fun theLibraryHasNoSidewaysOverflowAtAnySize() =
        runComposeUiTest {
            val entries = (1L..12L).map { game(it, "Game with a rather long name number $it", LibraryStatus.Playing) }
            for (size in sizes) {
                val fake = fakeLibrary(summary(playing = 1234), entries)
                inSize(size) { LibraryScreen(Modifier, libraryParts(fake)) }
                // The tabs track and the chips row scroll sideways by design.
                assertNothingClippedSideways(size, ignoring = setOf("Tab", "RadioButton"))
            }
        }

    private val tabCounts = mapOf(LibraryTab.Collection to 1234, LibraryTab.Wishlist to 12, LibraryTab.Lists to 3)
    private val phoneCounts = mapOf(LibraryTab.Collection to 33, LibraryTab.Wishlist to 9, LibraryTab.Lists to 3)

    @Test
    fun theTabsAreEqualThirdsWhenTheirLabelsFit() =
        runComposeUiTest {
            inSize(sizes[1]) { LibraryTabs(selected = LibraryTab.Collection, counts = phoneCounts, onSelect = {}) }
            val tabs = onAllNodes(hasClickAction()).fetchSemanticsNodes()
            assertEquals(3, tabs.size)
            val widths = tabs.map { it.size.width }
            assertTrue(widths.max() - widths.min() <= 1, "equal segments: $widths")
            val frame = onNodeWithTag("frame").fetchSemanticsNode().boundsInRoot
            assertTrue(tabs.all { it.boundsInRoot.right <= frame.right + 1f }, "the track fits the phone")
        }

    @Test
    fun theTabsKeepEverySegmentWholeAndScrollWhenTheirLabelsDoNotFit() =
        runComposeUiTest {
            inSize(sizes[0]) { LibraryTabs(selected = LibraryTab.Collection, counts = tabCounts, onSelect = {}) }
            val tabs = onAllNodes(hasClickAction()).fetchSemanticsNodes()
            assertEquals(3, tabs.size)
            for (tab in tabs) assertTrue(tab.size.width > 0 && tab.size.height > 0)
            // "Collection 1,234" at double text is wider than its third, so its segment grows and the track scrolls.
            assertTrue(tabs[0].size.width > tabs[2].size.width, "the long label has the room it needs")
            val frame = onNodeWithTag("frame").fetchSemanticsNode().boundsInRoot
            assertTrue(tabs.sumOf { it.size.width } > frame.width, "the track is wider than the phone, so it scrolls")
        }

    @Test
    fun aTrackThatScrollsShowsTheChosenTab() =
        runComposeUiTest {
            inSize(sizes[0]) { LibraryTabs(selected = LibraryTab.Lists, counts = tabCounts, onSelect = {}) }
            waitForIdle()

            // The visible bounds are clipped by the track, so the tab's own place says whether it is in view.
            val chosen = onNodeWithContentDescription("Lists, 3").fetchSemanticsNode()
            val left = chosen.positionInRoot.x
            val right = left + chosen.size.width
            val frame = onNodeWithTag("frame").fetchSemanticsNode().boundsInRoot
            assertTrue(right <= frame.right + 1f, "the chosen tab is in view: $left..$right in $frame")
            assertTrue(left >= frame.left - 1f, "and whole: $left..$right in $frame")
        }

    @Test
    fun anEmptyStateFillsTheSamePageColumnAsTheTabs() =
        runComposeUiTest {
            val fake = fakeLibrary(summary = summary())
            inSize(sizes[1]) { LibraryScreen(Modifier, libraryParts(fake)) }

            val tabs = onAllNodes(hasContentDescription("Collection, 0") or hasContentDescription("Lists, 0"))
            val bounds = tabs.fetchSemanticsNodes().map { it.boundsInRoot }
            val button = onNode(hasText("Discover games") and hasClickAction()).fetchSemanticsNode().boundsInRoot
            // The track pads its segments by 2 dp, so the page column is that much outside them.
            val slack = 3 * density.density
            assertTrue(abs(button.left - bounds.minOf { it.left }) <= slack, "no second gutter: $button $bounds")
            assertTrue(abs(button.right - bounds.maxOf { it.right }) <= slack, "full width: $button $bounds")
        }

    @Test
    fun thePickerContentScrollsToItsEndAtAnySize() =
        runComposeUiTest {
            val lists =
                (1..6).map {
                    PickerList(
                        list("4b1f3a2e-0c5d-4e6f-8a7b-00000000000$it", "List number $it", it),
                        it % 2 == 0,
                    )
                }
            val state =
                PickerState.Open(
                    7,
                    GameStanding.InCollection(LibraryStatus.Playing),
                    lists,
                    listsKnown = true,
                    listsFailed = false,
                    canCreateList = true,
                    caps = LibraryCaps(5000, 50, 500, 5000),
                )
            val target = PickerTarget(7, "A game with a long name that goes on", null, false, null, null)
            val actions = PickerActions({}, {}, { null }, {}, {}, {}, {}, {}, {})
            for (size in sizes) {
                inSize(size) { CollectionPickerContent(target, state, null, actions) }
                onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Done"))
                onNodeWithText("Done").assertIsDisplayed()
                assertNothingClippedSideways(size)
            }
        }
}
