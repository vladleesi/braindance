// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.releases

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.release_day_today
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TagTone
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.formatShortWeekday
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

private val CellWidth = 104.dp
private val CellMinHeight = 112.dp
private val DateSize = 30.sp

/**
 * The days of [week] in a row that scrolls to the screen's edges, each read as "Mon 7", with [today] outlined and
 * tagged. It opens with today in view, or the 1st of another month. A cell is only a date, never a button.
 */
@Composable
internal fun WeekRow(
    week: CalendarWeek,
    today: LocalDate,
    gutter: Dp,
    modifier: Modifier = Modifier,
) {
    val rowState = rememberLazyListState()
    LaunchedEffect(week) {
        val opened = week.days.indexOf(today).takeIf { it >= 0 } ?: week.days.indexOfFirst { it.day == 1 }
        rowState.scrollToItem(opened.coerceAtLeast(0))
    }
    LazyRow(
        state = rowState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = gutter),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        items(week.days, key = { it.toString() }) { day -> DayCell(day, isToday = day == today) }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    isToday: Boolean,
) {
    val weekday = day.formatShortWeekday()
    val todayWord = stringResource(Res.string.release_day_today)
    val spoken = if (isToday) "$weekday ${day.day}, $todayWord" else "$weekday ${day.day}"
    Column(
        modifier =
            Modifier
                .width(CellWidth)
                .heightIn(min = CellMinHeight)
                .background(surface, CornerShapes.large)
                .border(Dimens.one, if (isToday) foreground else surface, CornerShapes.large)
                .padding(horizontal = Dimens.space4, vertical = 14.dp)
                .clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        Text(weekday.uppercase(), style = productType.strap, color = textMuted, maxLines = 1)
        Text(day.day.toString(), style = productType.numeral(DateSize), maxLines = 1)
        if (isToday) Tag(text = todayWord, tone = TagTone.Yellow)
    }
}

@Preview(widthDp = 390)
@Composable
internal fun WeekRowPreview() {
    val today = LocalDate.parse("2026-12-08")
    BraindanceTheme { WeekRow(week = calendarWeek(today), today = today, gutter = Dimens.space4) }
}
