// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.giveaways

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.giveaway_details_ended
import dev.vladleesi.braindanceapp.resources.giveaway_details_ended_action
import dev.vladleesi.braindanceapp.resources.giveaway_details_ends_tomorrow
import dev.vladleesi.braindanceapp.resources.giveaway_details_free
import dev.vladleesi.braindanceapp.resources.giveaway_details_platforms
import dev.vladleesi.braindanceapp.resources.giveaway_details_price
import dev.vladleesi.braindanceapp.resources.giveaway_details_screen_get_giveaway
import dev.vladleesi.braindanceapp.resources.giveaway_details_see_current
import dev.vladleesi.braindanceapp.resources.giveaway_details_worth
import dev.vladleesi.braindanceapp.ui.components.InlineAction
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.SpacerTopBarWithStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.TagTone
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.game.Fact
import dev.vladleesi.braindanceapp.ui.game.FactValue
import dev.vladleesi.braindanceapp.ui.game.bottomLine
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.icons.ArrowUpRight
import dev.vladleesi.braindanceapp.ui.style.icons.ChevronRight
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.ParentPlatformType
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest
import dev.vladleesi.braindanceapp.utils.toContentDescription
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

// Beside the text in wide layouts, the image is about as wide as GamerPower made it.
private val ExpandedImageWidth = 448.dp
private val FactGap = Dimens.space10
private const val ENDED_IMAGE_ALPHA = 0.55f

/**
 * The top of the giveaway screen, in the theme's own colors with a 1 dp line at its end: the image, then what is given
 * away and whether it ends tomorrow, the title, until when it runs and its price, and the action that opens it.
 * [expanded] puts the text beside the image, for tablets and wide windows; on phones it stacks under the image and the
 * action spans the width.
 *
 * [onGetGiveaway] is null when there is no safe link. An ended giveaway dims its image and shows the action disabled,
 * so nobody follows a link that no longer gives anything away, with [onSeeCurrent] leading to the ones that do.
 */
@Composable
fun GiveawayHero(
    id: Int,
    details: GiveawayDetails,
    expanded: Boolean,
    onGetGiveaway: (() -> Unit)?,
    onSeeCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.bottomLine(line).pageColumn(pageGutter()).fillMaxWidth()) {
        SpacerTopBarWithStatusBarInsets()
        Spacer(Modifier.height(if (expanded) Dimens.space5 else Dimens.space1))
        if (expanded) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.space10),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GiveawayImage(id = id, details = details, modifier = Modifier.width(ExpandedImageWidth))
                HeroText(details, expanded = true, onGetGiveaway, onSeeCurrent, Modifier.weight(1f))
            }
            Spacer(Modifier.height(Dimens.space12))
        } else {
            GiveawayImage(id = id, details = details, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(Dimens.space4))
            HeroText(details, expanded = false, onGetGiveaway, onSeeCurrent)
            Spacer(Modifier.height(Dimens.space6))
        }
    }
}

/** The image at GamerPower's ratio; its size is set before it loads, so nothing moves when it arrives. */
@Composable
private fun GiveawayImage(
    id: Int,
    details: GiveawayDetails,
    modifier: Modifier,
) {
    AsyncImage(
        // Its own memory key: the card shows the same image at another size.
        model = rememberCachedImageRequest(data = details.imageUrl, memoryCacheKey = "gdi-$id"),
        contentDescription = details.title.toContentDescription(),
        contentScale = ContentScale.Crop,
        modifier =
            modifier
                .aspectRatio(GIVEAWAY_IMAGE_ASPECT_RATIO)
                .alpha(if (details.ending is GiveawayEnding.Ended) ENDED_IMAGE_ALPHA else 1f)
                .clip(CornerShapes.small)
                .background(control),
    )
}

@Composable
private fun HeroText(
    details: GiveawayDetails,
    expanded: Boolean,
    onGetGiveaway: (() -> Unit)?,
    onSeeCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        HeroTags(type = details.type, ending = details.ending)
        Text(
            text = details.title,
            style =
                (if (expanded) productType.display else productType.titleMobile)
                    .copy(lineBreak = LineBreak.Heading),
            modifier = Modifier.semantics { heading() },
        )
        HeroFacts(details, expanded)
        if (details.ending is GiveawayEnding.Ended) {
            EndedAction(expanded, onSeeCurrent)
        } else if (onGetGiveaway != null) {
            PrimaryButton(
                text = stringResource(Res.string.giveaway_details_screen_get_giveaway),
                onClick = onGetGiveaway,
                trailingIcon = ArrowUpRight,
                modifier = Modifier.padding(top = Dimens.space1).actionWidth(expanded),
            )
        }
    }
}

/** A button spans a phone's width, less the room its trail needs, and is as wide as its words beside the image. */
private fun Modifier.actionWidth(expanded: Boolean): Modifier =
    padding(end = Dimens.space2, bottom = Dimens.space1).then(if (expanded) Modifier else Modifier.fillMaxWidth())

/** A button that only says the giveaway is over, and the way to the current ones. */
@Composable
private fun EndedAction(
    expanded: Boolean,
    onSeeCurrent: () -> Unit,
) {
    Column(horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally) {
        PrimaryButton(
            text = stringResource(Res.string.giveaway_details_ended_action),
            onClick = {},
            enabled = false,
            modifier = Modifier.actionWidth(expanded),
        )
        InlineAction(
            label = AnnotatedString(stringResource(Res.string.giveaway_details_see_current)),
            onClick = onSeeCurrent,
        ) {
            Icon(ChevronRight, contentDescription = null, modifier = Modifier.size(Dimens.space4))
        }
    }
}

/** "Ends tomorrow" in yellow or "Ended", then what is given away. Nothing says "Free", since every giveaway is. */
@Composable
private fun HeroTags(
    type: String,
    ending: GiveawayEnding,
) {
    val endsTomorrow = ending is GiveawayEnding.EndsOn && ending.daysLeft == 1
    val ended = ending is GiveawayEnding.Ended
    if (type.isEmpty() && !endsTomorrow && !ended) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.space1),
        verticalArrangement = Arrangement.spacedBy(Dimens.space1),
    ) {
        if (endsTomorrow) {
            Tag(text = stringResource(Res.string.giveaway_details_ends_tomorrow), tone = TagTone.Yellow)
        }
        if (ended) Tag(text = stringResource(Res.string.giveaway_details_ended), color = textMuted)
        if (type.isNotEmpty()) Tag(text = type, color = textMuted)
    }
}

/** Until when it runs and its price, and beside the image its platforms too, each under a small label. */
@Composable
private fun HeroFacts(
    details: GiveawayDetails,
    expanded: Boolean,
) {
    val ends = endsFact(details.ending)
    val price: @Composable () -> Unit = {
        Fact(Res.string.giveaway_details_price) { Price(details.worth) }
    }
    if (expanded) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(FactGap),
            verticalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            ends?.let { fact -> Fact(fact.label) { FactValue(fact.value) } }
            price()
            if (details.platformNames.isNotEmpty()) {
                Fact(Res.string.giveaway_details_platforms) {
                    FactValue(details.platformNames.joinToString(", "))
                }
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            ends?.let { fact ->
                Box(Modifier.weight(1f)) { Fact(fact.label) { FactValue(fact.value) } }
            }
            Box(Modifier.weight(1f)) { price() }
        }
    }
}

/** "Free", with what it is [worth] struck through. */
@Composable
private fun Price(worth: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space2 - Dimens.micro)) {
        FactValue(stringResource(Res.string.giveaway_details_free))
        if (worth.isNotEmpty()) {
            val worthLabel = stringResource(Res.string.giveaway_details_worth, worth)
            Text(
                text = worth,
                // The color is in the style, since iOS draws the line in the style's color.
                style =
                    productType.label.copy(
                        color = textMuted,
                        fontWeight = FontWeight.Normal,
                        textDecoration = TextDecoration.LineThrough,
                    ),
                modifier = Modifier.semantics { contentDescription = worthLabel },
            )
        }
    }
}

private val PreviewDetails =
    GiveawayDetails(
        title = "A Sample Game (Epic Games) Giveaway",
        imageUrl = "",
        worth = "$24.99",
        type = "Game",
        claimedCount = 12_500,
        platforms = listOf(ParentPlatformType.PC),
        platformNames = listOf("PC", "Epic Games Store"),
        description = "Grab a free copy of A Sample Game and keep it forever.",
        claimSteps = listOf("Click the button to visit the giveaway page.", "Log in to your account."),
        ending = GiveawayEnding.EndsOn(date = LocalDate.parse("2026-11-20"), daysLeft = 2),
        addedOn = LocalDate.parse("2026-11-12"),
        openUrl = "https://example.com",
        sourceUrl = "https://example.com",
    )

@Preview
@Composable
internal fun GiveawayHeroCompactPreview() {
    BraindanceTheme(darkTheme = false) {
        GiveawayHero(
            id = 1,
            details = PreviewDetails,
            expanded = false,
            onGetGiveaway = {},
            onSeeCurrent = {},
            modifier = Modifier.background(background),
        )
    }
}

@Preview(widthDp = 1024)
@Composable
internal fun GiveawayHeroExpandedPreview() {
    BraindanceTheme {
        GiveawayHero(
            id = 1,
            details = PreviewDetails.copy(ending = GiveawayEnding.Ended(date = null)),
            expanded = true,
            onGetGiveaway = {},
            onSeeCurrent = {},
            modifier = Modifier.background(background),
        )
    }
}
