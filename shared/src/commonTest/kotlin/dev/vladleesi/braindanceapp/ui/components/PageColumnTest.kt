// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.Dimens
import kotlin.test.Test
import kotlin.test.assertEquals

class PageColumnTest {
    @Test
    fun aPhoneKeepsTheWholeWidthButTheGutters() {
        assertEquals(328.dp, pageContentWidth(availableWidth = 360.dp, gutter = Dimens.space4))
        assertEquals(Dimens.space4, pageSidePadding(availableWidth = 360.dp, gutter = Dimens.space4))
    }

    @Test
    fun anExpandedSidebarKeepsThirtyTwoDpGuttersAt1440() {
        // A 1440 dp window has 1200 dp left beside the expanded sidebar.
        assertEquals(1136.dp, pageContentWidth(availableWidth = 1200.dp, gutter = Dimens.space8))
        assertEquals(32.dp, pageSidePadding(availableWidth = 1200.dp, gutter = Dimens.space8))
    }

    @Test
    fun aWideWindowCentersTheColumnAtItsMaximumWidth() {
        // The content area beside the desktop sidebar in a 2560 dp window.
        assertEquals(1920.dp, pageContentWidth(availableWidth = 2328.dp, gutter = Dimens.space8))
        assertEquals(204.dp, pageSidePadding(availableWidth = 2328.dp, gutter = Dimens.space8))
    }

    @Test
    fun aReadingColumnCentersAtTheReadableWidth() {
        val readable = Dimens.readableTextWidth
        assertEquals(readable, pageContentWidth(availableWidth = 1688.dp, gutter = Dimens.space8, readable))
        assertEquals(484.dp, pageSidePadding(availableWidth = 1688.dp, gutter = Dimens.space8, readable))
    }

    @Test
    fun spaceNarrowerThanTheGuttersLeavesNoContentWidthAndNoNegativePadding() {
        assertEquals(0.dp, pageContentWidth(availableWidth = 20.dp, gutter = Dimens.space4))
        assertEquals(10.dp, pageSidePadding(availableWidth = 20.dp, gutter = Dimens.space4))
        assertEquals(0.dp, pageSidePadding(availableWidth = 0.dp, gutter = Dimens.space4))
    }
}
