// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGrid
import dev.vladleesi.braindanceapp.ui.components.library.LocalLibraryFreeHeight
import dev.vladleesi.braindanceapp.ui.components.library.blockItem
import dev.vladleesi.braindanceapp.ui.components.library.fullSpanItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * The wiring of the block's free height in the real grid (M3). `freeHeightOf` is covered on its own. This runs the
 * grid with a header and a block each taller than the window, and the page restored at the block, so the block was
 * never on screen at the top and the grid cannot measure the room under the header. Once the grid has laid out, the
 * block has to show.
 */
@OptIn(ExperimentalTestApi::class)
class LibraryFreeHeightWiringTest {
    @Test
    fun aBlockThatWasNeverAtTheTopShowsAfterTheGridHasLaidOut() =
        runComposeUiTest {
            val seen = mutableStateOf<Dp?>(null)
            with(ScreenHarness()) {
                show {
                    Box(Modifier.requiredSize(320.dp, 240.dp).testTag("frame")) {
                        LibraryGrid(
                            pager = null,
                            skeleton = false,
                            // A restored page starts at the block, which has not been on screen at the top.
                            gridState = rememberLazyGridState(initialFirstVisibleItemIndex = 1),
                            onLoadMore = {},
                            onRetryMore = {},
                            header = {
                                // Both are taller than the 240 dp window, so a page that starts at the block has
                                // the block, and not the header, as its first visible item.
                                fullSpanItem("header") { Box(Modifier.height(600.dp).testTag("header")) }
                                blockItem("block") {
                                    seen.value = LocalLibraryFreeHeight.current
                                    Box(Modifier.height(400.dp).testTag("block"))
                                }
                            },
                            card = {},
                        )
                    }
                }
            }
            waitForIdle()

            onNodeWithTag("block").assertExists()
            // The grid has laid out. The block has a height to centre in (none is left), not the one that hides it.
            assertNotEquals(Dp.Unspecified, seen.value, "the block waits for a layout that has already happened")
            assertEquals(0.dp, seen.value)
        }
}
