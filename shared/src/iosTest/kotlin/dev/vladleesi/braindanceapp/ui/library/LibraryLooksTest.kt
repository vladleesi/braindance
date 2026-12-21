// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryCaps
import dev.vladleesi.braindanceapp.data.repository.LibraryNoticeContent
import dev.vladleesi.braindanceapp.ui.components.library.CollectionPickerContent
import dev.vladleesi.braindanceapp.ui.components.library.HAIRLINE_TAG
import dev.vladleesi.braindanceapp.ui.components.library.LibraryNoticeHost
import dev.vladleesi.braindanceapp.ui.components.library.ListFormDialog
import dev.vladleesi.braindanceapp.ui.components.library.ListFormMode
import dev.vladleesi.braindanceapp.ui.components.library.NOTICE_TAG
import dev.vladleesi.braindanceapp.ui.components.library.PickerActions
import dev.vladleesi.braindanceapp.ui.components.library.PickerTarget
import dev.vladleesi.braindanceapp.ui.viewmodels.PickerList
import dev.vladleesi.braindanceapp.ui.viewmodels.PickerState
import kotlin.test.Test
import kotlin.test.assertNotEquals

/** Things only a drawn pixel can show: the rule above Delete list, and the toast's pill (L2, L3). */
@OptIn(ExperimentalTestApi::class)
class LibraryLooksTest {
    @Test
    fun theRuleAboveDeleteListIsDrawnInTheDividerColour() =
        runComposeUiTest {
            with(ScreenHarness()) {
                show {
                    ListFormDialog(ListFormMode.Edit, "Co-op nights", "", onSubmit = {
                        _,
                        _,
                        ->
                        null
                    }, onDismiss = {}, onDelete = {})
                }
            }
            waitForIdle()

            val bounds = onNodeWithTag(HAIRLINE_TAG).fetchSemanticsNode().boundsInRoot
            val dialog = onAllNodes(isRoot()).get(1).captureToImage().toPixelMap()
            val x = ((bounds.left + bounds.right) / 2).toInt()
            val on = dialog[x, bounds.top.toInt()]
            val above = dialog[x, bounds.top.toInt() - 8]

            assertNotEquals(above, on, "the card's own colour above and the rule are told apart")
        }

    @Test
    fun theToastIsAPillNotARoundedRectangle() =
        runComposeUiTest {
            val fake = FakeLibraryRepository()
            mainClock.autoAdvance = false
            with(ScreenHarness()) { show { LibraryNoticeHost(repository = fake, onViewList = {}) } }
            mainClock.advanceTimeBy(10)
            fake.postNotice(LibraryNoticeContent.AddedToStatus(LibraryStatus.Playing), undo = {})
            mainClock.advanceTimeBy(600)

            val pill = onNodeWithTag(NOTICE_TAG).captureToImage().toPixelMap()
            // The top edge in the middle: filled in either shape, and clear of the words.
            val middle = pill[pill.width / 2, EDGE_Y]
            val corner = pill[EDGE_X, EDGE_Y]

            // Two pixels below the top edge a 44 dp pill starts about 13 pixels in; a 16 dp rounded rectangle, 8.
            assertNotEquals(middle, corner, "the corner is empty")
        }

    @Test
    fun aTickedListBoxIsFilledAndAnUntickedOneIsNot() =
        runComposeUiTest {
            val lists =
                listOf(
                    PickerList(list("4b1f3a2e-0c5d-4e6f-8a7b-000000000001", "Ticked", 3), ticked = true),
                    PickerList(list("4b1f3a2e-0c5d-4e6f-8a7b-000000000002", "Plain", 3), ticked = false),
                )
            val state =
                PickerState.Open(
                    7,
                    GameStanding.NotInLibrary,
                    lists,
                    listsKnown = true,
                    listsFailed = false,
                    canCreateList = true,
                    caps = LibraryCaps(5000, 50, 500, 5000),
                )
            val target = PickerTarget(7, "Zelda", null, adult = false, expected = null, opener = null)
            val actions = PickerActions({}, {}, { null }, {}, {}, {}, {}, {}, {})
            with(ScreenHarness()) {
                show { Box(Modifier.size(400.dp, 1200.dp)) { CollectionPickerContent(target, state, null, actions) } }
            }
            waitForIdle()

            fun boxPixel(name: String): Color {
                val row = onNodeWithContentDescription(name)
                val bounds = row.fetchSemanticsNode().boundsInRoot
                val image = row.captureToImage().toPixelMap()
                // Inside the box, above the tick and clear of its outline. The row's text sits 12 dp in, and the 18 dp
                // box is centred in the 28 dp column of marks, so it spans 17 to 35 dp: 22 dp across, 6 dp above the
                // middle.
                val x = (BOX_FILL_PROBE_X_DP * density.density).toInt()
                val y = (bounds.height / 2 - BOX_FILL_PROBE_ABOVE_DP * density.density).toInt()
                return image[x, y]
            }

            assertNotEquals(boxPixel("Ticked, 3 games"), boxPixel("Plain, 3 games"), "the ticked box is filled")
        }

    private companion object {
        const val BOX_FILL_PROBE_X_DP = 22f
        const val BOX_FILL_PROBE_ABOVE_DP = 6f
        const val EDGE_X = 11
        const val EDGE_Y = 2
    }
}
