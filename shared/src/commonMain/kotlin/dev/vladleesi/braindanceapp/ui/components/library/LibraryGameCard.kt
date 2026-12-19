// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_card_adult
import dev.vladleesi.braindanceapp.resources.library_card_change
import dev.vladleesi.braindanceapp.resources.library_card_remove_unavailable
import dev.vladleesi.braindanceapp.resources.library_card_unavailable
import dev.vladleesi.braindanceapp.resources.library_card_unavailable_body
import dev.vladleesi.braindanceapp.ui.components.COVER_ASPECT_RATIO
import dev.vladleesi.braindanceapp.ui.components.CardCover
import dev.vladleesi.braindanceapp.ui.components.CardCoverSkeleton
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.secondary
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import dev.vladleesi.braindanceapp.utils.placeholderSemantics
import dev.vladleesi.braindanceapp.utils.shimmerEffect
import org.jetbrains.compose.resources.stringResource

/** The most a game id may be for its page to open: the pages take an Int. */
internal fun Long.isOpenableGameId(): Boolean = this in 1..Int.MAX_VALUE

/**
 * A game on a Library page: its cover, a title of two lines (a one-line title keeps the second, so the lines under the
 * cards line up) and one line saying where it stands ([subLabel]). The card is one button named
 * "{title}, Adult, {sub-label}". A tap opens the game, and a long press opens the picker, which a screen reader's
 * action menu offers too, so there is no badge over the cover. A game IGDB no longer lists shows as "Unavailable game":
 * a tap opens the picker too, where it can be removed. [quickActionFocus] lets the picker return focus to the card.
 */
@Composable
internal fun LibraryGameCard(
    item: LibraryItem,
    subLabel: String?,
    onOpen: (gameId: Long) -> Unit,
    onQuickAction: () -> Unit,
    modifier: Modifier = Modifier,
    quickActionFocus: FocusRequester = remember { FocusRequester() },
) {
    val facts = item.facts
    val title = facts?.name ?: stringResource(Res.string.library_card_unavailable)
    val shownLabel = if (facts == null) stringResource(Res.string.library_card_unavailable_body) else subLabel
    val opens = facts != null && item.gameId.isOpenableGameId()
    val interactionSource = remember { MutableInteractionSource() }
    val actionLabel =
        if (facts == null) {
            stringResource(Res.string.library_card_remove_unavailable)
        } else {
            stringResource(Res.string.library_card_change, title)
        }
    Column(
        modifier =
            modifier.libraryGameButton(
                name = libraryGameName(title, adult = facts?.adult == true, label = shownLabel),
                actionLabel = actionLabel,
                interactionSource = interactionSource,
                quickActionFocus = quickActionFocus,
                onQuickAction = onQuickAction,
                onTap = { if (opens) onOpen(item.gameId) else onQuickAction() },
            ),
    ) {
        CardArt(facts = facts, id = item.gameId, title = title, interactionSource = interactionSource)
        Text(
            text = title,
            style = productType.meta.copy(fontWeight = FontWeight.SemiBold),
            color = foreground,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.space2),
        )
        if (shownLabel != null) {
            Text(
                text = shownLabel,
                style = MaterialTheme.typography.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Dimens.micro),
            )
        }
    }
}

/**
 * The placeholder for a [LibraryGameCard], as tall as the card to the pixel: a cover, a title of two lines, and a line
 * for where the game stands when the page says one ([showLabel]), with bars where the text goes. It is hidden from
 * screen readers, as a placeholder is.
 */
@Composable
internal fun LibraryCardSkeleton(
    showLabel: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.placeholderSemantics()) {
        CardCoverSkeleton(aspectRatio = COVER_ASPECT_RATIO)
        TextSkeleton(
            style = productType.meta.copy(fontWeight = FontWeight.SemiBold),
            lines = 2,
            fractions = listOf(CARD_SKELETON_FULL_LINE, CARD_SKELETON_SHORT_LINE),
            modifier = Modifier.padding(top = Dimens.space2),
        )
        if (showLabel) {
            TextSkeleton(
                style = MaterialTheme.typography.caption,
                lines = 1,
                fractions = listOf(CARD_SKELETON_LABEL_LINE),
                modifier = Modifier.padding(top = Dimens.micro),
            )
        }
    }
}

/**
 * Bars where [lines] lines of text in [style] go, each as wide as [fractions] of the room. The height is what the text
 * measures to, from the same text engine and so the same pixels, not a rounding of a sum of lines: the rows under it
 * do not drift. Nothing is laid out as text, so a screen reader has no text to find.
 */
@Composable
private fun TextSkeleton(
    style: TextStyle,
    lines: Int,
    fractions: List<Float>,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val height =
        remember(measurer, style, lines) {
            measurer.measure(text = List(lines) { "A" }.joinToString("\n"), style = style, maxLines = lines).size.height
        }
    Column(
        modifier =
            modifier.fillMaxWidth().layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, height))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            },
    ) {
        for (fraction in fractions) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                Box(
                    Modifier
                        .testTag(CARD_SKELETON_BAR_TAG)
                        .fillMaxWidth(fraction)
                        .fillMaxHeight(SKELETON_BAR_HEIGHT_FRACTION)
                        .clip(CornerShapes.small)
                        .shimmerEffect(),
                )
            }
        }
    }
}

/** What tests find a card placeholder's bars by. */
internal const val CARD_SKELETON_BAR_TAG = "library-card-skeleton-bar"

private const val SKELETON_BAR_HEIGHT_FRACTION = 0.7f
private const val CARD_SKELETON_FULL_LINE = 0.9f
private const val CARD_SKELETON_SHORT_LINE = 0.7f
private const val CARD_SKELETON_LABEL_LINE = 0.4f

@Composable
private fun CardArt(
    facts: LibraryGameFacts?,
    id: Long,
    title: String,
    interactionSource: MutableInteractionSource,
) {
    val coverUrl = facts?.coverUrl
    if (facts == null || facts.adult || coverUrl.isNullOrBlank()) {
        // No image: a quiet tile. An adult game is tagged and never shows art.
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(COVER_ASPECT_RATIO)
                    .clip(CornerShapes.small)
                    .background(secondary),
            contentAlignment = Alignment.Center,
        ) {
            if (facts?.adult == true) {
                Tag(text = stringResource(Res.string.library_card_adult))
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.caption,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(Dimens.space2),
                )
            }
        }
    } else {
        CardCover(
            imageUrl = coverUrl,
            memoryCacheKey = "lib-$id",
            contentDescription = title,
            aspectRatio = COVER_ASPECT_RATIO,
            interactionSource = interactionSource,
            withEcho = true,
        )
    }
}

@Preview
@Composable
internal fun LibraryGameCardDarkPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            LibraryGameCard(
                item =
                    LibraryItem(
                        1,
                        GameStanding.InCollection(LibraryStatus.Playing),
                        LibraryGameFacts("Hollow Knight: Silksong", null, null, adult = false),
                        addedOn = null,
                    ),
                subLabel = "Playing",
                onOpen = {},
                onQuickAction = {},
                modifier = Modifier.size(width = 120.dp, height = 220.dp),
            )
        }
    }
}

@Preview
@Composable
internal fun LibraryGameCardLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Column(Modifier.padding(Dimens.space4)) {
            LibraryGameCard(
                item = LibraryItem(2, GameStanding.NotInLibrary, null, addedOn = null),
                subLabel = null,
                onOpen = {},
                onQuickAction = {},
                modifier = Modifier.size(width = 120.dp, height = 220.dp),
            )
        }
    }
}

@Preview
@Composable
internal fun LibraryCardSkeletonDarkPreview() {
    BraindanceTheme {
        Row(Modifier.padding(Dimens.space4), horizontalArrangement = Arrangement.spacedBy(Dimens.space3)) {
            LibraryCardSkeleton(showLabel = true, modifier = Modifier.width(PREVIEW_SKELETON_WIDTH))
            LibraryCardSkeleton(showLabel = false, modifier = Modifier.width(PREVIEW_SKELETON_WIDTH))
        }
    }
}

@Preview
@Composable
internal fun LibraryCardSkeletonLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Row(Modifier.padding(Dimens.space4)) {
            LibraryCardSkeleton(showLabel = true, modifier = Modifier.width(PREVIEW_SKELETON_WIDTH))
        }
    }
}

private val PREVIEW_SKELETON_WIDTH = 120.dp
