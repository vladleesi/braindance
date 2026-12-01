// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.style

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.system.desktopLayout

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
    val space18 = 72.dp

    val radiusSm = 6.dp
    val radiusMd = 8.dp
    val radiusLg = 12.dp
    val radiusXl = 16.dp
    val radiusPill = 999.dp

    val trailSm = 2.dp
    val trailMd = 3.dp
    val primaryHoverLift = 1.dp
    val primaryPressShift = 2.dp
    val coverLift = 3.dp
    val focusStroke = 2.dp
    val focusOffset = 3.dp
    const val MOTION_MILLIS = 120

    val controlSm = 36.dp
    val controlMd = 40.dp
    val controlLg = 48.dp
    val controlXl = 52.dp
    val touchMin = 44.dp
    val mobileAppBarHeight = 64.dp
    val desktopHeaderHeight = 72.dp
    val sidebarCollapsedWidth = 88.dp
    val sidebarExpandedWidth = 240.dp
    val detailsRailWidth = 300.dp

    private val mobileTopBarHeight = mobileAppBarHeight
    private val desktopTopBarHeight = controlXl
    val one = 1.dp
    val micro = 2.dp
    val tiny = space1
    val small = space2
    val compact = space3
    val medium = space4
    val large = space8
    val extraLarge = mobileAppBarHeight

    val gameCardWidth = 144.dp
    val gameCardHeight = 192.dp

    val giveAwayCardWidth = 200.dp

    val giveAwayCardDetailsWidth = 300.dp
    val giveAwayCardDetailsHeight = 141.dp

    // A screen's own bar. In the desktop layout it sits under the header, so it is as compact as the header. Phones and
    // tablets give their large titles more room.
    val topBarHeight: Dp
        @Composable
        get() = if (desktopLayout() != null) desktopTopBarHeight else mobileTopBarHeight

    // The bar over a page's hero (game, giveaway, and event pages) and over their loading and error states: the same on
    // every layout, so Back stays in one place while a page loads.
    val heroTopBarHeight = mobileTopBarHeight

    // A bar with a back button has this height on every screen and layout, so Back sits where it does on a game page.
    val backTopBarHeight = heroTopBarHeight

    // The widest a block of running text gets: about 80 characters a line, however wide the window is. Pages that are
    // a single column of text or rows, such as Profile, use it as their width.
    val readableTextWidth = 720.dp

    val pageMaxWidth = 1280.dp

    val statusBarInsets
        @Composable
        get() = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val topBarHeightWithInsets: Dp
        @Composable
        get() = statusBarInsets + topBarHeight

    val heroTopBarHeightWithInsets: Dp
        @Composable
        get() = statusBarInsets + heroTopBarHeight
}
