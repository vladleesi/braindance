// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.Dimens
import kotlin.test.Test
import kotlin.test.assertEquals

class PageColumnTest {
    @Test
    fun aPhoneKeepsTheWholeWidthButTheGutters() {
        assertEquals(328.dp, pageContentWidth(availableWidth = 360.dp, gutter = Dimens.medium))
        assertEquals(Dimens.medium, pageSidePadding(availableWidth = 360.dp, gutter = Dimens.medium))
    }

    @Test
    fun anExpandedSidebarKeepsFortyDpGuttersAt1440() {
        // A 1440 dp window has 1200 dp left beside the expanded sidebar.
        assertEquals(1120.dp, pageContentWidth(availableWidth = 1200.dp, gutter = Dimens.space10))
        assertEquals(40.dp, pageSidePadding(availableWidth = 1200.dp, gutter = Dimens.space10))
    }

    @Test
    fun aWideWindowCentersTheColumnAtItsMaximumWidth() {
        // The content area beside the desktop sidebar in a 2560 dp window.
        assertEquals(1280.dp, pageContentWidth(availableWidth = 2320.dp, gutter = Dimens.space10))
        assertEquals(520.dp, pageSidePadding(availableWidth = 2320.dp, gutter = Dimens.space10))
    }

    @Test
    fun aReadingColumnCentersAtTheReadableWidth() {
        val readable = Dimens.readableTextWidth
        assertEquals(readable, pageContentWidth(availableWidth = 1688.dp, gutter = Dimens.large, readable))
        assertEquals(484.dp, pageSidePadding(availableWidth = 1688.dp, gutter = Dimens.large, readable))
    }

    @Test
    fun spaceNarrowerThanTheGuttersLeavesNoContentWidthAndNoNegativePadding() {
        assertEquals(0.dp, pageContentWidth(availableWidth = 20.dp, gutter = Dimens.medium))
        assertEquals(10.dp, pageSidePadding(availableWidth = 20.dp, gutter = Dimens.medium))
        assertEquals(0.dp, pageSidePadding(availableWidth = 0.dp, gutter = Dimens.medium))
    }
}
