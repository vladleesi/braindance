// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.home

import ChevronLeft
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.event_in_days
import dev.vladleesi.braindanceapp.resources.home_screen_releasing_this_week
import dev.vladleesi.braindanceapp.resources.release_day_tomorrow
import dev.vladleesi.braindanceapp.resources.release_week_day_description
import dev.vladleesi.braindanceapp.resources.release_week_end_body
import dev.vladleesi.braindanceapp.resources.release_week_end_title
import dev.vladleesi.braindanceapp.resources.release_week_more_count
import dev.vladleesi.braindanceapp.resources.release_week_more_on
import dev.vladleesi.braindanceapp.resources.release_week_more_on_description
import dev.vladleesi.braindanceapp.resources.release_week_more_today
import dev.vladleesi.braindanceapp.resources.release_week_more_today_description
import dev.vladleesi.braindanceapp.resources.release_week_out_today
import dev.vladleesi.braindanceapp.resources.release_week_see_anticipated
import dev.vladleesi.braindanceapp.resources.release_week_today_description
import dev.vladleesi.braindanceapp.resources.weekday_friday
import dev.vladleesi.braindanceapp.resources.weekday_monday
import dev.vladleesi.braindanceapp.resources.weekday_saturday
import dev.vladleesi.braindanceapp.resources.weekday_sunday
import dev.vladleesi.braindanceapp.resources.weekday_thursday
import dev.vladleesi.braindanceapp.resources.weekday_tuesday
import dev.vladleesi.braindanceapp.resources.weekday_wednesday
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.components.CarouselSection
import dev.vladleesi.braindanceapp.ui.components.GameCard
import dev.vladleesi.braindanceapp.ui.components.GameCardSkeleton
import dev.vladleesi.braindanceapp.ui.components.InlineAction
import dev.vladleesi.braindanceapp.ui.components.ParallelogramShape
import dev.vladleesi.braindanceapp.ui.components.cardClickable
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.brandInk
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.style.trailYellow
import dev.vladleesi.braindanceapp.utils.formatLongMonthDay
import dev.vladleesi.braindanceapp.utils.formatMonthDay
import dev.vladleesi.braindanceapp.utils.shimmerEffect
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val WeekCardWidth = 132.dp
private val DayGap = Dimens.space6
private val DayHeaderHeight = 44.dp
private val DayRuleHeight = 2.dp
private val DateToRuleGap = 10.dp
private val DayRuleMinWidth = Dimens.space4
private val TodayTagHeight = 18.dp
private val TodayTagPadding = 7.dp
private val EndNoteWidth = 232.dp
private val EndNoteHeight = 176.dp

// The note sits level with the covers: below the day header and the gap under it.
private val EndNoteTop = DayHeaderHeight + Dimens.space3

// As tall as a loaded day's header, so nothing moves when the week arrives.
private val PlaceholderHeaderHeight = DayHeaderHeight
private val PlaceholderNumberWidth = 34.dp
private val PlaceholderNumberHeight = 28.dp
private val PlaceholderNameWidth = 76.dp
private val PlaceholderNameHeight = 14.dp
private val DayNumberStyle
    @Composable get() =
        productType.scoreMobile.copy(fontSize = 28.sp, lineHeight = 1.em)
private const val COVER_ASPECT_RATIO = 3f / 4f
private const val SEE_MORE_CHEVRON_ROTATION = 180f
private const val PLACEHOLDER_DAY_COUNT = 4
private const val PLACEHOLDER_COVERS_PER_DAY = 2
private const val DAY_CONTENT_TYPE = "release_day"
private const val END_NOTE_KEY = "end"

/**
 * Releasing this week on Home: the days from today through the next six that have games, each under its date, with
 * its first games and a tile that counts the rest. Today leads with the yellow Out today tag. A day's date stays at
 * the row's start while its games scroll under it, and the row ends with a note that the week ends there.
 */
@Composable
internal fun ReleaseWeekSection(
    state: SectionState<ReleaseDay>,
    onRetry: () -> Unit,
    onGameClick: (id: Int) -> Unit,
    onNavigate: (NavKey) -> Unit,
    gutter: Dp,
    modifier: Modifier = Modifier,
) {
    val rowState = rememberLazyListState()
    CarouselSection(
        title = stringResource(Res.string.home_screen_releasing_this_week),
        state = state,
        modifier = modifier,
        onRetry = onRetry,
        onSeeAll = { onNavigate(BottomBarRoute.ReleasesRoute) },
        horizontalPadding = gutter,
        itemSpacing = DayGap,
        rowState = rowState,
        skeleton = { ReleaseDayPlaceholder() },
    ) { days ->
        items(days, key = { day -> day.date.toString() }, contentType = { DAY_CONTENT_TYPE }) { day ->
            ReleaseDayColumn(
                day = day,
                rowState = rowState,
                onGameClick = onGameClick,
                onMore = { onNavigate(BottomBarRoute.ReleasesRoute) },
            )
        }
        days.firstOrNull()?.let { first ->
            item(key = END_NOTE_KEY) {
                WeekEndNote(
                    games = days.sumOf { it.gameCount },
                    lastDay = first.weekEnd.formatMonthDay(),
                    onAnticipated = { onNavigate(CompilationRoute(Compilation.Anticipated)) },
                )
            }
        }
    }
}

@Composable
private fun ReleaseDayColumn(
    day: ReleaseDay,
    rowState: LazyListState,
    onGameClick: (id: Int) -> Unit,
    onMore: () -> Unit,
) {
    val weekday = stringResource(day.date.dayOfWeek.nameResource())
    val today = day.daysFromToday == 0
    // A lazy row gives its items no width to fill, so the day takes its tiles' width and the header's rule fills it.
    val tiles = day.games.size + if (day.more > 0) 1 else 0
    val dayWidth = WeekCardWidth * tiles + Dimens.space3 * (tiles - 1).coerceAtLeast(0)
    Column(
        modifier = Modifier.width(dayWidth.coerceAtLeast(WeekCardWidth)),
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        ReleaseDayHeader(day = day, weekday = weekday, rowState = rowState)
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space3)) {
            day.games.forEach { game ->
                GameCard(
                    card = game,
                    onClick = onGameClick,
                    showTitle = true,
                    showLabel = false,
                    modifier = Modifier.width(WeekCardWidth),
                )
            }
            if (day.more > 0) {
                MoreTile(
                    count = stringResource(Res.string.release_week_more_count, day.more),
                    label =
                        if (today) {
                            stringResource(Res.string.release_week_more_today)
                        } else {
                            stringResource(Res.string.release_week_more_on, weekday)
                        },
                    description =
                        if (today) {
                            pluralStringResource(Res.plurals.release_week_more_today_description, day.more, day.more)
                        } else {
                            pluralStringResource(
                                Res.plurals.release_week_more_on_description,
                                day.more,
                                day.more,
                                weekday,
                            )
                        },
                    onClick = onMore,
                )
            }
        }
    }
}

/**
 * A day's date in large italic numerals, then Out today and the weekday for today, or the weekday and how far off it
 * is for another day, then a rule to the end of the day's games. Screen readers hear the day as one sentence.
 */
@Composable
private fun ReleaseDayHeader(
    day: ReleaseDay,
    weekday: String,
    rowState: LazyListState,
) {
    val today = day.daysFromToday == 0
    val sentence =
        pluralStringResource(
            Res.plurals.release_week_day_description,
            day.gameCount,
            weekday,
            day.date.formatLongMonthDay(),
            day.gameCount,
        )
    val description = if (today) stringResource(Res.string.release_week_today_description, sentence) else sentence
    val distance =
        if (day.daysFromToday == 1) {
            stringResource(Res.string.release_day_tomorrow)
        } else {
            pluralStringResource(Res.plurals.event_in_days, day.daysFromToday, day.daysFromToday)
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(DayHeaderHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier
                    .stickToRowStart(rowState, day.date.toString())
                    // Above the rule, which it covers as it slides over it, with its own space before the rule.
                    .zIndex(1f)
                    .background(background)
                    .padding(end = DateToRuleGap)
                    .clearAndSetSemantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            Text(text = day.date.day.toString(), style = DayNumberStyle, color = text, maxLines = 1)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (today) {
                    OutTodayTag()
                } else {
                    Text(
                        text = weekday,
                        style = productType.meta.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.35.em),
                        color = text,
                        maxLines = 1,
                    )
                }
                Text(
                    text = if (today) weekday else distance,
                    style = productType.caption.copy(lineHeight = 1.35.em),
                    color = textMuted,
                    maxLines = 1,
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .widthIn(min = DayRuleMinWidth)
                    .height(DayRuleHeight)
                    .background(line),
        )
    }
}

/**
 * Keeps this element at the row's start while the item [key] of [rowState] scrolls past it, as far as the item's own
 * width allows. It reads the scroll position only when it places, so scrolling composes nothing.
 */
private fun Modifier.stickToRowStart(
    rowState: LazyListState,
    key: Any,
): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            val item = rowState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
            // An item's offset is 0 when it starts at the row's padding, and negative once it scrolls under it.
            val shift = item?.let { (-it.offset).coerceIn(0, (it.size - placeable.width).coerceAtLeast(0)) } ?: 0
            placeable.placeRelative(shift, 0)
        }
    }

@Composable
private fun OutTodayTag() {
    Box(
        modifier =
            Modifier
                .padding(start = 2.dp)
                .height(TodayTagHeight)
                .background(trailYellow, ParallelogramShape)
                .padding(horizontal = TodayTagPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(Res.string.release_week_out_today).uppercase(),
            style =
                productType.caption.copy(
                    fontSize = 11.sp,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.05.em,
                ),
            color = brandInk,
            maxLines = 1,
        )
    }
}

/** The tile after a day's first games: how many more come out that day, which opens Releases. */
@Composable
private fun MoreTile(
    count: String,
    label: String,
    description: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Dimens.radiusMd)
    Column(
        modifier =
            Modifier
                .width(WeekCardWidth)
                .aspectRatio(COVER_ASPECT_RATIO)
                .border(1.dp, line, shape)
                .cardClickable(interactionSource, onClick)
                .clearAndSetSemantics { contentDescription = description }
                .padding(horizontal = Dimens.space3),
        verticalArrangement = Arrangement.spacedBy(Dimens.space1, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = count, style = DayNumberStyle.copy(fontSize = 26.sp, lineHeight = 1.1.em), color = text)
        Text(text = label, style = productType.caption, color = textMuted, maxLines = 2)
    }
}

/** The end of the week, level with the covers: how many games it held, and where more games wait. */
@Composable
private fun WeekEndNote(
    games: Int,
    lastDay: String,
    onAnticipated: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .padding(top = EndNoteTop)
                .width(EndNoteWidth)
                .height(EndNoteHeight)
                .border(1.dp, line, RoundedCornerShape(Dimens.radiusMd))
                .padding(horizontal = Dimens.space5),
        verticalArrangement = Arrangement.spacedBy(Dimens.space1, Alignment.CenterVertically),
    ) {
        Text(
            text = stringResource(Res.string.release_week_end_title),
            style = productType.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            color = text,
        )
        Text(
            text = pluralStringResource(Res.plurals.release_week_end_body, games, games, lastDay),
            style = productType.meta.copy(fontWeight = FontWeight.Normal),
            color = textMuted,
        )
        InlineAction(
            label = AnnotatedString(stringResource(Res.string.release_week_see_anticipated)),
            onClick = onAnticipated,
            modifier = Modifier.heightIn(min = Dimens.touchMin),
        ) {
            Icon(
                imageVector = ChevronLeft,
                contentDescription = null,
                tint = text,
                modifier = Modifier.size(Dimens.space4).rotate(SEE_MORE_CHEVRON_ROTATION),
            )
        }
    }
}

/** A day while the week loads: a header of two bars over a rule, and two covers. */
@Composable
private fun ReleaseDayPlaceholder() {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
        Column(modifier = Modifier.height(PlaceholderHeaderHeight)) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(PlaceholderNumberWidth, PlaceholderNumberHeight)
                        .clip(RoundedCornerShape(Dimens.radiusSm))
                        .shimmerEffect(),
                )
                Box(
                    Modifier
                        .size(PlaceholderNameWidth, PlaceholderNameHeight)
                        .clip(RoundedCornerShape(Dimens.space1))
                        .shimmerEffect(),
                )
            }
            Box(
                Modifier
                    .padding(top = 6.dp)
                    .width(WeekCardWidth * PLACEHOLDER_COVERS_PER_DAY + Dimens.space3)
                    .height(DayRuleHeight)
                    .background(line),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space3)) {
            repeat(PLACEHOLDER_COVERS_PER_DAY) {
                GameCardSkeleton(showTitle = true, showLabel = false, modifier = Modifier.width(WeekCardWidth))
            }
        }
    }
}

private fun DayOfWeek.nameResource(): StringResource =
    when (this) {
        DayOfWeek.MONDAY -> Res.string.weekday_monday
        DayOfWeek.TUESDAY -> Res.string.weekday_tuesday
        DayOfWeek.WEDNESDAY -> Res.string.weekday_wednesday
        DayOfWeek.THURSDAY -> Res.string.weekday_thursday
        DayOfWeek.FRIDAY -> Res.string.weekday_friday
        DayOfWeek.SATURDAY -> Res.string.weekday_saturday
        DayOfWeek.SUNDAY -> Res.string.weekday_sunday
    }

// A busy today and a quiet day three days on.
private val PreviewToday = LocalDate.parse("2026-12-11")
private val PreviewLaterDay = LocalDate.parse("2026-12-14")
private const val PREVIEW_LATER_OFFSET = 3
private const val PREVIEW_TODAY_GAMES = 4
private const val PREVIEW_TODAY_MORE = 6
private const val PREVIEW_LATER_GAME_ID = 5

@Preview(widthDp = 390)
@Composable
internal fun ReleaseWeekSectionPreview() {
    val game = { id: Int -> GameCardModel(id = id, title = "Sample game $id", backgroundImageUrl = "") }
    BraindanceTheme {
        Column(
            modifier = Modifier.background(background).padding(vertical = Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            ReleaseWeekSection(
                state =
                    SectionState.Success(
                        listOf(
                            ReleaseDay(PreviewToday, 0, (1..PREVIEW_TODAY_GAMES).map(game), more = PREVIEW_TODAY_MORE),
                            ReleaseDay(
                                PreviewLaterDay,
                                PREVIEW_LATER_OFFSET,
                                listOf(game(PREVIEW_LATER_GAME_ID)),
                                more = 0,
                            ),
                        ),
                    ),
                onRetry = {},
                onGameClick = {},
                onNavigate = {},
                gutter = Dimens.space4,
            )
            ReleaseWeekSection(
                state = SectionState.Loading,
                onRetry = {},
                onGameClick = {},
                onNavigate = {},
                gutter = Dimens.space4,
            )
        }
    }
}
