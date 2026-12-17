// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.ui.components.library.LibraryChips
import dev.vladleesi.braindanceapp.ui.components.library.sectionCounts
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The Library's chips run edge to edge, as every sideways scroller does. Inside a column the page insets by 16 dp, the
 * row still spans the whole 390 dp width. Its first chip starts at the gutter and the last one ends at the gutter after
 * a scroll, so the chips slide out at the screen's edge and not at the gutter.
 */
@OptIn(ExperimentalTestApi::class)
class LibraryChipsEdgeTest {
    @Test
    fun theChipsScrollThroughTheGutterToTheScreensEdge() =
        runComposeUiTest {
            val gutter = 16.dp
            setContent {
                BraindanceTheme {
                    // A page column that insets its content by the gutter, as the Library's grid does.
                    Box(Modifier.size(390.dp, 200.dp).padding(horizontal = gutter)) {
                        LibraryChips(
                            selected = LibrarySection.All,
                            counts = sectionCounts(9, emptyMap()),
                            onSelect = {},
                            parentInset = gutter,
                        )
                    }
                }
            }
            waitForIdle()
            val density = density.density
            // The scroll container itself, which the row bleeds out to the screen's edges: not the wrapper around it.
            val row = onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
            assertEquals(0f, row.left, "the row starts at the screen's edge, not at the gutter")
            assertEquals(390f * density, row.right, "and ends at the other edge")

            val first = onNodeWithText("All games", substring = true).fetchSemanticsNode().boundsInRoot
            assertEquals(gutter.value * density, first.left, 1f, "the first chip still starts at the gutter")

            repeat(3) { onNode(hasScrollAction()).performTouchInput { swipeLeft() } }
            waitForIdle()
            val last = onNodeWithText("Dropped", substring = true).fetchSemanticsNode().boundsInRoot
            assertEquals(
                (390f - gutter.value) * density,
                last.right,
                1f,
                "the last chip ends at the gutter once scrolled to the end",
            )
        }
}
