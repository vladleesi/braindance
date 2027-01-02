// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.releases

import ChevronLeft
import SlidersHorizontal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.navigation_releases
import dev.vladleesi.braindanceapp.resources.releases_filter_all
import dev.vladleesi.braindanceapp.resources.releases_filter_coming_soon
import dev.vladleesi.braindanceapp.resources.releases_filter_events
import dev.vladleesi.braindanceapp.resources.releases_filter_wishlist
import dev.vladleesi.braindanceapp.resources.releases_next_month
import dev.vladleesi.braindanceapp.resources.releases_previous_month
import dev.vladleesi.braindanceapp.resources.releases_upcoming_description
import dev.vladleesi.braindanceapp.resources.releases_upcoming_title
import dev.vladleesi.braindanceapp.ui.components.ButtonSize
import dev.vladleesi.braindanceapp.ui.components.ComingSoonAction
import dev.vladleesi.braindanceapp.ui.components.ComingSoonCardMaxWidth
import dev.vladleesi.braindanceapp.ui.components.PlannedChips
import dev.vladleesi.braindanceapp.ui.components.PlannedPage
import dev.vladleesi.braindanceapp.ui.components.PlannedPanel
import dev.vladleesi.braindanceapp.ui.components.TonalIconButton
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.pageWidth
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.icons.ChevronRight
import dev.vladleesi.braindanceapp.utils.currentLocalDate
import dev.vladleesi.braindanceapp.utils.formatMonthYear
import org.jetbrains.compose.resources.stringResource

/**
 * The release calendar's preview: the week of a month that its two buttons choose, and the filters and the agenda to
 * come. It opens on this week.
 */
@Composable
fun ReleasesScreen(modifier: Modifier) {
    val navigator = LocalNavigator.current
    val gutter = pageGutter()
    // Today is read once, so a page that stays open past midnight keeps showing the day it was opened on.
    val today = remember { currentLocalDate() }
    var monthsAway by rememberSaveable { mutableIntStateOf(0) }
    val week = remember(today, monthsAway) { calendarWeek(today, monthsAway) }
    val filterNote = stringResource(Res.string.releases_filter_coming_soon)
    PlannedPage(
        title = stringResource(Res.string.navigation_releases),
        kicker = week.shownFor.formatMonthYear(),
        kickerActions = { MonthButtons(onStep = { step -> monthsAway += step }) },
        onProfileClick = { navigator.navigate(ProfileRoute) },
        action = { ComingSoonAction(imageVector = SlidersHorizontal, label = filterNote) },
        modifier = modifier,
    ) {
        WeekRow(week = week, today = today, gutter = gutter, modifier = Modifier.pageWidth(gutter))
        PlannedChips(
            labels =
                listOf(
                    stringResource(Res.string.releases_filter_all),
                    stringResource(Res.string.releases_filter_wishlist),
                    stringResource(Res.string.releases_filter_events),
                ),
            note = { filterNote },
        )
        PlannedPanel(
            title = stringResource(Res.string.releases_upcoming_title),
            description = stringResource(Res.string.releases_upcoming_description),
            modifier = Modifier.pageColumn(gutter).widthIn(max = ComingSoonCardMaxWidth),
        )
    }
}

@Composable
private fun MonthButtons(onStep: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space1)) {
        TonalIconButton(
            icon = ChevronLeft,
            shape = CornerShapes.pill,
            size = ButtonSize.Compact,
            modifier = Modifier.size(Dimens.touchMin),
            contentDescription = stringResource(Res.string.releases_previous_month),
            onClick = { onStep(-1) },
        )
        TonalIconButton(
            icon = ChevronRight,
            shape = CornerShapes.pill,
            size = ButtonSize.Compact,
            modifier = Modifier.size(Dimens.touchMin),
            contentDescription = stringResource(Res.string.releases_next_month),
            onClick = { onStep(1) },
        )
    }
}
