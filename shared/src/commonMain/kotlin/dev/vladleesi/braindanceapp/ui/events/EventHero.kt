// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.event_dates_range
import dev.vladleesi.braindanceapp.resources.event_fact_date
import dev.vladleesi.braindanceapp.resources.event_fact_time
import dev.vladleesi.braindanceapp.resources.event_open_stream
import dev.vladleesi.braindanceapp.resources.event_time_your_zone
import dev.vladleesi.braindanceapp.resources.event_watch
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.SpacerTopBarWithStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TagTone
import dev.vladleesi.braindanceapp.ui.components.label
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageContentWidth
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.game.Fact
import dev.vladleesi.braindanceapp.ui.game.FactValue
import dev.vladleesi.braindanceapp.ui.game.bottomLine
import dev.vladleesi.braindanceapp.ui.game.hairlines
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.ArrowUpRight
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.eventTimeRange
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest
import org.jetbrains.compose.resources.stringResource

// The logo sits beside the text from this much page width on; narrower, it spans the width above the text.
private val BesideLogoMinWidth = 720.dp
private val LogoWidthExpanded = 450.dp
private const val LOGO_ASPECT_RATIO = 16f / 9f
private val FactGapExpanded = Dimens.space10

private val SkeletonTagWidth = 72.dp
private val SkeletonTagHeight = 28.dp
private val SkeletonTitleHeightExpanded = 44.dp
private val SkeletonTitleHeightCompact = 34.dp
private val SkeletonFactsHeight = 40.dp
private val SkeletonButtonWidth = 140.dp
private const val SKELETON_TITLE_FRACTION = 0.7f
private const val SKELETON_FACTS_FRACTION = 0.5f

/**
 * The top of the event screen, in the theme's own colors with a 1 dp line at its end: the logo, or the date plate of an
 * event without one, the status, the name, the date and time, and the action that opens the stream. It starts under the
 * top bar and the status bar. From [BesideLogoMinWidth] of page width the text is beside the logo. Under it the logo
 * spans the width and the facts become a row between hairlines. The time says "your time" only beside the logo, where
 * there is room.
 */
@Composable
internal fun EventHero(
    event: EventCardModel,
    onWatch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    EventHeroLayout(modifier = modifier, logo = { EventHeroArt(event, it) }) { textModifier, expanded ->
        EventHeroText(event, onWatch, textModifier, expanded)
    }
}

/** The hero's shape before the event arrives, in the theme's neutral, so nothing moves when it does. */
@Composable
internal fun EventHeroSkeleton(modifier: Modifier = Modifier) {
    EventHeroLayout(modifier = modifier, logo = {
        HeroBlock(it.aspectRatio(LOGO_ASPECT_RATIO))
    }) { textModifier, expanded ->
        EventHeroTextSkeleton(textModifier, expanded)
    }
}

/**
 * The event's logo in a 16:9 frame, as the event cards have it. A logo of another shape shows whole inside it.
 */
@Composable
internal fun EventHeroLogo(
    url: String,
    modifier: Modifier,
) {
    AsyncImage(
        model = rememberCachedImageRequest(data = url, memoryCacheKey = "event-hero-$url"),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.aspectRatio(LOGO_ASPECT_RATIO).clip(CornerShapes.small).background(control),
    )
}

/** The event's logo, or a plate with its date when it has none. */
@Composable
private fun EventHeroArt(
    event: EventCardModel,
    modifier: Modifier,
) {
    val date = plateDate(event.startDateIso)
    if (event.logoUrl.isBlank() && date != null) {
        DatePlate(day = date, modifier = modifier.aspectRatio(LOGO_ASPECT_RATIO).clip(CornerShapes.small))
    } else {
        EventHeroLogo(event.logoUrl, modifier)
    }
}

@Composable
private fun EventHeroLayout(
    modifier: Modifier,
    logo: @Composable (Modifier) -> Unit,
    text: @Composable (Modifier, expanded: Boolean) -> Unit,
) {
    val gutter = pageGutter()
    BoxWithConstraints(modifier.fillMaxWidth().bottomLine(line)) {
        val expanded = pageContentWidth(maxWidth, gutter) >= BesideLogoMinWidth
        Column(Modifier.pageColumn(gutter).fillMaxWidth()) {
            SpacerTopBarWithStatusBarInsets()
            if (expanded) {
                Spacer(Modifier.height(Dimens.space5))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.space10),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    logo(Modifier.width(LogoWidthExpanded))
                    text(Modifier.weight(1f, fill = false), true)
                }
                Spacer(Modifier.height(Dimens.space12))
            } else {
                Spacer(Modifier.height(Dimens.space1))
                logo(Modifier.fillMaxWidth())
                Spacer(Modifier.height(Dimens.space4))
                text(Modifier.fillMaxWidth(), false)
                Spacer(Modifier.height(Dimens.space6))
            }
        }
    }
}

@Composable
private fun EventHeroText(
    event: EventCardModel,
    onWatch: (String) -> Unit,
    modifier: Modifier,
    expanded: Boolean,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        Tag(
            text = stringResource(event.status.label),
            tone = if (event.status == EventStatus.LIVE) TagTone.Yellow else TagTone.Outline,
            color = textMuted,
        )
        Text(
            text = event.name,
            style =
                (if (expanded) productType.display else productType.titleMobile)
                    .copy(lineBreak = LineBreak.Heading),
            color = foreground,
            modifier = Modifier.semantics { heading() },
        )
        EventFacts(event, expanded)
        event.watchUrl?.let { url -> EventWatchButton(event.status, fullWidth = !expanded, onClick = { onWatch(url) }) }
    }
}

/** The date and the time, each with a small label over it. A time the event does not have is left out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventFacts(
    event: EventCardModel,
    expanded: Boolean,
) {
    val date = event.endDay?.let { stringResource(Res.string.event_dates_range, event.startDay, it) } ?: event.startDay
    val time = event.endTime?.let { eventTimeRange(event.startTime, it) } ?: event.startTime
    val timeText = if (expanded && time.isNotEmpty()) stringResource(Res.string.event_time_your_zone, time) else time
    val dateFact: @Composable () -> Unit = { Fact(Res.string.event_fact_date) { FactValue(date) } }
    val timeFact: (@Composable () -> Unit)? =
        timeText.takeIf { it.isNotEmpty() }?.let { value -> { Fact(Res.string.event_fact_time) { FactValue(value) } } }
    if (expanded) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(FactGapExpanded),
            verticalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            dateFact()
            timeFact?.invoke()
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().hairlines(line).padding(vertical = Dimens.space3 + Dimens.micro),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            Box(Modifier.weight(1f)) { dateFact() }
            timeFact?.let { fact -> Box(Modifier.weight(1f)) { fact() } }
        }
    }
}

@Composable
private fun EventWatchButton(
    status: EventStatus,
    fullWidth: Boolean,
    onClick: () -> Unit,
) {
    PrimaryButton(
        text =
            stringResource(
                if (status == EventStatus.UPCOMING) {
                    Res.string.event_open_stream
                } else {
                    Res.string.event_watch
                },
            ),
        onClick = onClick,
        trailingIcon = ArrowUpRight,
        modifier =
            Modifier
                // Leave room around the button for its trail and keyboard focus ring.
                .padding(top = Dimens.space1, end = Dimens.space2, bottom = Dimens.space2)
                .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier),
    )
}

@Composable
private fun EventHeroTextSkeleton(
    modifier: Modifier,
    expanded: Boolean,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        HeroBlock(Modifier.width(SkeletonTagWidth).height(SkeletonTagHeight), CornerShapes.pill)
        HeroBlock(
            Modifier
                .fillMaxWidth(SKELETON_TITLE_FRACTION)
                .height(if (expanded) SkeletonTitleHeightExpanded else SkeletonTitleHeightCompact),
        )
        HeroBlock(Modifier.fillMaxWidth(if (expanded) SKELETON_FACTS_FRACTION else 1f).height(SkeletonFactsHeight))
        HeroBlock(
            Modifier
                .then(if (expanded) Modifier.width(SkeletonButtonWidth) else Modifier.fillMaxWidth())
                .height(Dimens.controlLg),
            CornerShapes.pill,
        )
    }
}

@Composable
private fun HeroBlock(
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape = CornerShapes.small,
) {
    Box(modifier.background(control, shape))
}

private val PreviewWidthCompact: Dp = 390.dp
private val PreviewWidthExpanded: Dp = 1040.dp

@Preview
@Composable
internal fun EventHeroPreview() {
    BraindanceTheme {
        EventHero(
            PreviewEvent.copy(startTime = "7:00 PM", endTime = "8:00 PM"),
            {},
            Modifier.width(PreviewWidthExpanded),
        )
    }
}

@Preview
@Composable
internal fun EventHeroCompactPreview() {
    BraindanceTheme {
        EventHero(
            PreviewEvent.copy(startTime = "7:00 PM", endTime = "8:00 PM"),
            {},
            Modifier.width(PreviewWidthCompact),
        )
    }
}

@Preview
@Composable
internal fun EventHeroSkeletonPreview() {
    BraindanceTheme { EventHeroSkeleton(Modifier.width(PreviewWidthExpanded)) }
}
