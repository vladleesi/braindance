// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.events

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.navigation.externalLink
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.event_dates_range
import dev.vladleesi.braindanceapp.resources.event_fact_date
import dev.vladleesi.braindanceapp.resources.event_fact_time
import dev.vladleesi.braindanceapp.resources.event_time_your_zone
import dev.vladleesi.braindanceapp.resources.event_watch
import dev.vladleesi.braindanceapp.ui.components.ButtonPalette
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.SpacerTopBarWithStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.details.Fact
import dev.vladleesi.braindanceapp.ui.components.details.FactValue
import dev.vladleesi.braindanceapp.ui.components.details.hairlines
import dev.vladleesi.braindanceapp.ui.components.home.PreviewEvent
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageContentWidth
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroLine
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.icons.ArrowUpRight
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.viewmodels.EventCardModel
import dev.vladleesi.braindanceapp.ui.viewmodels.EventStatus
import dev.vladleesi.braindanceapp.utils.eventTimeRange
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest
import org.jetbrains.compose.resources.stringResource

// The logo sits beside the text from this much page width on; narrower, it spans the width above the text.
private val BesideLogoMinWidth = 720.dp
private val LogoWidthExpanded = 450.dp
private const val LOGO_ASPECT_RATIO = 16f / 9f
private val FactGapExpanded = Dimens.space10

// IGDB's logos are 284 x 160, a little wider than 16:9. Within this much of the frame's ratio the logo stretches to
// fill it, which no eye can see, instead of leaving a one-pixel sliver of the frame at its sides.
private const val NEARLY_FRAME_RATIO = 0.02f

/** Fills the frame when the image is nearly its ratio, and fits inside it otherwise, so a logo is never cut. */
private object FillWhenNearlyFramed : ContentScale {
    override fun computeScaleFactor(
        srcSize: Size,
        dstSize: Size,
    ): ScaleFactor {
        val fill = ContentScale.FillBounds.computeScaleFactor(srcSize, dstSize)
        val nearly = kotlin.math.abs(fill.scaleX / fill.scaleY - 1f) <= NEARLY_FRAME_RATIO
        return if (nearly) fill else ContentScale.Fit.computeScaleFactor(srcSize, dstSize)
    }
}

private val SkeletonTagWidth = 72.dp
private val SkeletonTagHeight = 28.dp
private val SkeletonTitleHeightExpanded = 44.dp
private val SkeletonTitleHeightCompact = 34.dp
private val SkeletonFactsHeight = 40.dp
private val SkeletonButtonWidth = 140.dp
private const val SKELETON_TITLE_FRACTION = 0.7f
private const val SKELETON_FACTS_FRACTION = 0.5f

/**
 * The top of the event screen. It is Ink in both themes: the logo, the status, the name, the date and time, and the
 * action that opens the stream. It starts under the top bar and the status bar, so the back and share controls sit on
 * it. [BesideLogoMinWidth] of page width puts the text beside the logo; below it the logo spans the width and the
 * facts become a row between hairlines. The time says "your time" only beside the logo, where there is room.
 */
@Composable
internal fun EventHero(
    event: EventCardModel,
    onWatch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    EventHeroLayout(modifier = modifier, logo = { EventHeroLogo(event.logoUrl, it) }) { textModifier, expanded ->
        EventHeroText(event, onWatch, textModifier, expanded)
    }
}

/** The hero's shape before the event arrives, in the hero's own neutral, so nothing moves when it does. */
@Composable
internal fun EventHeroSkeleton(modifier: Modifier = Modifier) {
    EventHeroLayout(modifier = modifier, logo = {
        HeroBlock(it.aspectRatio(LOGO_ASPECT_RATIO))
    }) { textModifier, expanded ->
        EventHeroTextSkeleton(textModifier, expanded)
    }
}

/**
 * The event's logo in a 16:9 frame in the hero's own neutral, so it looks the same in both themes. The frame keeps its
 * size before the image loads and if there is none.
 */
@Composable
private fun EventHeroLogo(
    url: String,
    modifier: Modifier,
) {
    AsyncImage(
        model = rememberCachedImageRequest(data = url, memoryCacheKey = "event-hero-$url"),
        contentDescription = null,
        contentScale = FillWhenNearlyFramed,
        modifier = modifier.aspectRatio(LOGO_ASPECT_RATIO).clip(CornerShapes.small).background(heroControl),
    )
}

@Composable
private fun EventHeroLayout(
    modifier: Modifier,
    logo: @Composable (Modifier) -> Unit,
    text: @Composable (Modifier, expanded: Boolean) -> Unit,
) {
    val gutter = pageGutter()
    BoxWithConstraints(modifier.fillMaxWidth().background(hero)) {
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
                Spacer(Modifier.height(Dimens.space4))
                logo(Modifier.fillMaxWidth())
                Spacer(Modifier.height(Dimens.space4))
                text(Modifier.fillMaxWidth(), false)
                Spacer(Modifier.height(Dimens.space4))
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
            color = if (event.status == EventStatus.LIVE) heroText else heroTextMuted,
            borderColor = heroLine,
        )
        Text(
            text = event.name,
            style = if (expanded) productType.display else productType.titleMobile,
            color = heroText,
            modifier = Modifier.semantics { heading() },
        )
        EventFacts(event, expanded)
        event.watchUrl?.let { url -> EventWatchButton(fullWidth = !expanded, onClick = { onWatch(url) }) }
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
            modifier = Modifier.fillMaxWidth().hairlines().padding(vertical = Dimens.space3 + Dimens.micro),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            Box(Modifier.weight(1f)) { dateFact() }
            timeFact?.let { fact -> Box(Modifier.weight(1f)) { fact() } }
        }
    }
}

@Composable
private fun EventWatchButton(
    fullWidth: Boolean,
    onClick: () -> Unit,
) {
    PrimaryButton(
        text = stringResource(Res.string.event_watch),
        onClick = onClick,
        palette = ButtonPalette.OnDarkBackground,
        trailingIcon = ArrowUpRight,
        modifier =
            Modifier
                // Leave room around the button for its trail and keyboard focus ring.
                .padding(top = Dimens.space1, end = Dimens.space2, bottom = Dimens.space2)
                .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .externalLink(onClick),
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
    Box(modifier.background(heroControl, shape))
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
