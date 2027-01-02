// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.giveaways

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.giveaway_details_ends_tomorrow
import dev.vladleesi.braindanceapp.resources.giveaway_details_worth
import dev.vladleesi.braindanceapp.ui.components.CardCover
import dev.vladleesi.braindanceapp.ui.components.CardCoverSkeleton
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TagTone
import dev.vladleesi.braindanceapp.ui.components.TextLineSkeleton
import dev.vladleesi.braindanceapp.ui.components.cardClickable
import dev.vladleesi.braindanceapp.ui.components.pictureEndTag
import dev.vladleesi.braindanceapp.ui.components.pictureTag
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.secondaryText
import dev.vladleesi.braindanceapp.utils.ParentPlatformType
import dev.vladleesi.braindanceapp.utils.displayName
import org.jetbrains.compose.resources.stringResource

// GamerPower images are 460 x 215.
internal const val GIVEAWAY_IMAGE_ASPECT_RATIO = 460f / 215f
private const val TITLE_LINES = 2
private const val FACT_SEPARATOR = " · "
private const val SKELETON_TITLE_FRACTION = 0.7f
private const val SKELETON_CAPTION_FRACTION = 0.4f

/**
 * A giveaway card for every platform: the image, a yellow tag when the offer ends tomorrow and its kind as an ink tag,
 * then the title and one line of facts. It never says it is free, since every giveaway is. The caller sets the width,
 * and the image keeps the GamerPower aspect ratio inside it.
 */
@Composable
fun GiveawayCard(
    item: GiveawayItemModel,
    onClick: (id: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(modifier = modifier.cardClickable(interactionSource) { onClick(item.id) }) {
        CardCover(
            imageUrl = item.image,
            memoryCacheKey = "gwc-${item.id}",
            contentDescription = item.title,
            aspectRatio = GIVEAWAY_IMAGE_ASPECT_RATIO,
            interactionSource = interactionSource,
        ) {
            if (item.endsTomorrow) {
                Tag(
                    text = stringResource(Res.string.giveaway_details_ends_tomorrow),
                    tone = TagTone.Yellow,
                    modifier = Modifier.pictureTag(),
                )
            }
            if (item.type.isNotEmpty()) {
                // The kind takes the left edge when it is the only tag.
                val place =
                    if (item.endsTomorrow) Modifier.align(Alignment.TopEnd).pictureEndTag() else Modifier.pictureTag()
                Tag(text = item.type, tone = TagTone.Ink, modifier = place)
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.subtitle1,
            maxLines = TITLE_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.space2),
        )
        GiveawayFacts(item, Modifier.padding(top = Dimens.micro))
    }
}

/** The platforms, how long it runs, and its worth struck through, with a dot between them. */
@Composable
private fun GiveawayFacts(
    item: GiveawayItemModel,
    modifier: Modifier = Modifier,
) {
    val plainFacts = item.platforms.mapNotNull { platform -> platform.displayName } + item.endDate
    val facts = plainFacts.filter { fact -> fact.isNotEmpty() }
    if (facts.isEmpty() && item.worth.isEmpty()) return
    val worth =
        item.worth
            .takeIf { it.isNotEmpty() }
            ?.let { stringResource(Res.string.giveaway_details_worth, it) }
    Text(
        text =
            buildAnnotatedString {
                append(facts.joinToString(FACT_SEPARATOR))
                if (item.worth.isNotEmpty()) {
                    if (facts.isNotEmpty()) append(FACT_SEPARATOR)
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(item.worth) }
                }
            },
        // The color is in the style, since iOS draws the line through the price in the style's color.
        style = MaterialTheme.typography.caption.copy(color = secondaryText),
        // The line through the price is only seen, so a screen reader hears "Worth" with it.
        modifier = modifier.semantics { contentDescription = (facts + listOfNotNull(worth)).joinToString() },
    )
}

/** The loading placeholder for a [GiveawayCard] of the same width. */
@Composable
fun GiveawayCardSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        CardCoverSkeleton(aspectRatio = GIVEAWAY_IMAGE_ASPECT_RATIO)
        TextLineSkeleton(
            style = MaterialTheme.typography.subtitle1,
            widthFraction = SKELETON_TITLE_FRACTION,
            modifier = Modifier.padding(top = Dimens.space2),
        )
        TextLineSkeleton(
            style = MaterialTheme.typography.caption,
            widthFraction = SKELETON_CAPTION_FRACTION,
            modifier = Modifier.padding(top = Dimens.micro),
        )
    }
}

@Preview
@Composable
internal fun GiveawayCardPreview() {
    BraindanceTheme {
        Row(
            modifier = Modifier.background(background).padding(Dimens.space4),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            GiveawayCard(
                item =
                    GiveawayItemModel(
                        id = 1,
                        image = "",
                        title = "Sample giveaway",
                        worth = "$19.99",
                        endDate = "3 days",
                        platforms = listOf(ParentPlatformType.PC),
                        type = "Game",
                        endsTomorrow = true,
                    ),
                onClick = {},
                modifier = Modifier.width(Dimens.artCardWidth),
            )
            GiveawayCardSkeleton(modifier = Modifier.width(Dimens.artCardWidth))
        }
    }
}
