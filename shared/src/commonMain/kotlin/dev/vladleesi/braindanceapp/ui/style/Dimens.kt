// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object Dimens {
    val space1 = 4.dp
    val space2 = 8.dp
    val space3 = 12.dp
    val space4 = 16.dp
    val space5 = 20.dp
    val space6 = 24.dp
    val space8 = 32.dp
    val space10 = 40.dp
    val space12 = 48.dp
    val space16 = 64.dp
    val space18 = 72.dp

    val radiusSm = 6.dp
    val radiusMd = 8.dp
    val radiusLg = 12.dp
    val radiusXl = 16.dp
    val radiusPill = 999.dp

    /** The gap between stacked or neighbouring buttons: a primary button's trail reaches 6 dp, 9 dp on hover. */
    val buttonGap = 12.dp
    val trailSm = 2.dp
    val trailMd = 3.dp
    val primaryHoverLift = 1.dp
    val primaryPressShift = 2.dp
    val focusStroke = 2.dp
    val focusOffset = 3.dp
    const val MOTION_MILLIS = 120

    val controlSm = 36.dp
    val controlLg = 48.dp
    val controlXl = 52.dp
    val touchMin = 44.dp
    val mobileAppBarHeight = 64.dp

    /** The Library's bar: its search is a field in the page, so the bar holds the title and two buttons only. */
    val libraryTopBarHeight = 56.dp
    val detailsRailWidth = 300.dp

    val one = 1.dp
    val micro = 2.dp

    val gameCardWidth = 144.dp
    val gameCardHeight = 192.dp

    val giveAwayCardWidth = 200.dp

    val giveAwayCardDetailsWidth = 300.dp
    val giveAwayCardDetailsHeight = 141.dp

    // A screen's own bar, which gives its large title room.
    val topBarHeight: Dp = mobileAppBarHeight

    // Game Details sets the back button's position for every screen, including loading and error states.
    val backTopBarHeight: Dp = mobileAppBarHeight + space1

    // The widest a block of running text gets: about 80 characters a line, however wide the window is. Pages that are
    // a single column of text or rows, such as Profile, use it as their width.
    val readableTextWidth = 720.dp

    /** Sign-in and its steps: one narrow column of fields, as in the Echo guide. */
    val authFormWidth = 440.dp

    val pageMaxWidth = 1920.dp

    val statusBarInsets
        @Composable
        get() = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val topBarHeightWithInsets: Dp
        @Composable
        get() = statusBarInsets + topBarHeight

    val backTopBarHeightWithInsets: Dp
        @Composable
        get() = statusBarInsets + backTopBarHeight
}
