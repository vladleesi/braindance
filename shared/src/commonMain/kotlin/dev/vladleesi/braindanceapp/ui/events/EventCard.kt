// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.events

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.event_in_days
import dev.vladleesi.braindanceapp.resources.event_logo_missing
import dev.vladleesi.braindanceapp.resources.event_today
import dev.vladleesi.braindanceapp.resources.home_events_title
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.components.CardCover
import dev.vladleesi.braindanceapp.ui.components.CardCoverSkeleton
import dev.vladleesi.braindanceapp.ui.components.CarouselSection
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TagTone
import dev.vladleesi.braindanceapp.ui.components.TextLineSkeleton
import dev.vladleesi.braindanceapp.ui.components.cardClickable
import dev.vladleesi.braindanceapp.ui.components.label
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.components.pictureTag
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.secondaryText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val NAME_SKELETON_FRACTION = 0.75f
private const val STATUS_SKELETON_FRACTION = 0.5f

// The board's event frame, and the shape of nearly every IGDB event logo.
private const val EVENT_LOGO_RATIO = 16f / 9f

@Composable
internal fun EventsCarousel(
    events: SectionState<EventCardModel>,
    onRetry: () -> Unit,
    navigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val width = Modifier.width(Dimens.artCardWidth)
    CarouselSection(
        title = stringResource(Res.string.home_events_title),
        state = events,
        onRetry = onRetry,
        onSeeAll = { navigate(EventsRoute()) },
        skeleton = { EventCardSkeleton(width) },
        modifier = modifier,
        horizontalPadding = pageGutter(),
    ) { events ->
        items(events.size, key = { events[it].id }, contentType = { "event" }) { index ->
            val event = events[index]
            EventCard(event, { navigate(EventsRoute(event.id)) }, width)
        }
    }
}

/**
 * An event's card: its logo, or the date plate when it has none, its name, and when it is. "Live now" is a yellow tag
 * and "Ended" an ink one. An event still to come has no tag, since the line under its name says when.
 */
@Composable
internal fun EventCard(
    event: EventCardModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val date =
        when (val label = event.cardDate) {
            is EventDateLabel.Today -> stringResource(Res.string.event_today, label.time)
            is EventDateLabel.InDays -> pluralStringResource(Res.plurals.event_in_days, label.days, label.days)
            // The day alone: a card has no room for the time, which the event's page shows.
            is EventDateLabel.Absolute -> event.startDay
        }
    val status = stringResource(event.status.label)
    Column(
        modifier =
            modifier
                .semantics { contentDescription = "${event.name}, $date, $status" }
                .cardClickable(interaction, onClick),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        EventLogo(event.logoUrl, interactionSource = interaction, startDateIso = event.startDateIso) {
            EventStatusTag(event.status, Modifier.pictureTag())
        }
        Column(
            modifier = Modifier.clearAndSetSemantics {},
            verticalArrangement = Arrangement.spacedBy(Dimens.micro),
        ) {
            Text(
                event.name,
                style = MaterialTheme.typography.subtitle1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                date,
                style = MaterialTheme.typography.caption,
                color = secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * An event's logo in a fixed 16:9 frame, as the board draws it. A logo of another shape shows whole inside it. An event
 * with no logo shows its day, [startDateIso], on the date plate. [tags] stand on the picture.
 */
@Composable
internal fun EventLogo(
    url: String,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    startDateIso: String = "",
    tags: @Composable BoxScope.() -> Unit = {},
) {
    CardCover(
        imageUrl = url,
        memoryCacheKey = "event-$url",
        contentDescription = stringResource(Res.string.event_logo_missing),
        aspectRatio = EVENT_LOGO_RATIO,
        interactionSource = interactionSource,
        modifier = modifier.clearAndSetSemantics {},
        contentScale = ContentScale.Fit,
        emptyArt = plateDate(startDateIso)?.let { day -> { DatePlate(day) } },
        tags = tags,
    )
}

@Composable
internal fun EventLogoSkeleton(modifier: Modifier = Modifier) {
    CardCoverSkeleton(aspectRatio = EVENT_LOGO_RATIO, modifier = modifier)
}

/** An event's status on its picture, or nothing while the event is still to come. */
@Composable
private fun EventStatusTag(
    status: EventStatus,
    modifier: Modifier = Modifier,
) {
    when (status) {
        EventStatus.LIVE -> Tag(stringResource(status.label), modifier, tone = TagTone.Yellow)
        EventStatus.ENDED -> Tag(stringResource(status.label), modifier, tone = TagTone.Ink)
        EventStatus.UPCOMING -> Unit
    }
}

@Composable
internal fun EventCardSkeleton(modifier: Modifier = Modifier) {
    Column(modifier) {
        EventLogoSkeleton()
        TextLineSkeleton(
            MaterialTheme.typography.subtitle1,
            widthFraction = NAME_SKELETON_FRACTION,
            modifier = Modifier.padding(top = Dimens.space2),
        )
        TextLineSkeleton(
            MaterialTheme.typography.caption,
            widthFraction = STATUS_SKELETON_FRACTION,
            modifier = Modifier.padding(top = Dimens.micro),
        )
    }
}

internal val PreviewEvent =
    EventCardModel(
        id = 1,
        name = "Indie Showcase",
        logoUrl = "",
        status = EventStatus.LIVE,
        cardDate = EventDateLabel.Today("19:00"),
        startDate = "Nov 21, 2026, 19:00",
        startDateIso = "2026-11-21",
        endDate = "Nov 21, 2026, 20:00",
        watchUrl = "https://example.com",
    )

@Preview
@Composable
internal fun EventsCarouselPreview() {
    BraindanceTheme { EventsCarousel(SectionState.Success(listOf(PreviewEvent)), {}, {}) }
}

@Preview
@Composable
internal fun EventCardPreview() {
    BraindanceTheme { EventCard(PreviewEvent, {}, Modifier.width(Dimens.artCardWidth)) }
}

@Preview
@Composable
internal fun EventLogoPreview() {
    BraindanceTheme { EventLogo("", Modifier.width(Dimens.artCardWidth)) }
}

@Preview
@Composable
internal fun EventLogoSkeletonPreview() {
    BraindanceTheme { EventLogoSkeleton(Modifier.width(Dimens.artCardWidth)) }
}

@Preview
@Composable
internal fun EventCardSkeletonPreview() {
    BraindanceTheme { EventCardSkeleton(Modifier.width(Dimens.artCardWidth)) }
}
