// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.home

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.release_day_today
import dev.vladleesi.braindanceapp.resources.release_day_tomorrow
import dev.vladleesi.braindanceapp.resources.trending_reason_full_release
import dev.vladleesi.braindanceapp.resources.trending_reason_new_platform
import dev.vladleesi.braindanceapp.resources.trending_reason_new_release
import dev.vladleesi.braindanceapp.resources.trending_reason_now_on_platform
import dev.vladleesi.braindanceapp.resources.trending_reason_showcased
import dev.vladleesi.braindanceapp.resources.weekday_friday
import dev.vladleesi.braindanceapp.resources.weekday_monday
import dev.vladleesi.braindanceapp.resources.weekday_saturday
import dev.vladleesi.braindanceapp.resources.weekday_sunday
import dev.vladleesi.braindanceapp.resources.weekday_thursday
import dev.vladleesi.braindanceapp.resources.weekday_tuesday
import dev.vladleesi.braindanceapp.resources.weekday_wednesday
import dev.vladleesi.braindanceapp.ui.components.COVER_ASPECT_RATIO
import dev.vladleesi.braindanceapp.ui.components.CardCover
import dev.vladleesi.braindanceapp.ui.components.CardCoverSkeleton
import dev.vladleesi.braindanceapp.ui.components.TextLineSkeleton
import dev.vladleesi.braindanceapp.ui.components.cardClickable
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.productType
import kotlinx.datetime.DayOfWeek
import org.jetbrains.compose.resources.stringResource

private val RankTileSize = 28.dp

// The art to its title.
private val CoverToTitleGap = Dimens.space2

private const val SKELETON_TITLE_FRACTION = 0.7f
private const val SKELETON_CAPTION_FRACTION = 0.4f
private const val SKELETON_FULL_LINE_FRACTION = 0.9f

/**
 * A game card for every platform: the cover, and with [showTitle] the title and its label, such as the trending
 * reason or the day it releases, below it. The title always takes [titleLines] lines, so cards in a row keep one
 * height. The caller sets the width, such as a fixed width in a carousel or a weighted cell in a desktop row; the
 * cover keeps the 3:4 ratio inside it. The cover's image description names the game either way.
 */
@Composable
fun GameCard(
    card: GameCardModel,
    onClick: (id: Int) -> Unit,
    showTitle: Boolean,
    modifier: Modifier = Modifier,
    titleLines: Int = 1,
    rank: Int? = null,
    showLabel: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(modifier = modifier.cardClickable(interactionSource) { onClick(card.id) }) {
        CardCover(
            imageUrl = card.backgroundImageUrl,
            // Each style has its own key: a desktop row shows them at different sizes, and a shared key would make
            // the memory cache swap one decoded size for the other.
            memoryCacheKey = if (showTitle) "gct-${card.id}" else "gcc-${card.id}",
            titleOnPlate = !showTitle,
            contentDescription = card.title,
            aspectRatio = COVER_ASPECT_RATIO,
            interactionSource = interactionSource,
            withEcho = true,
        ) {
            if (rank != null) {
                Box(
                    modifier =
                        Modifier
                            .padding(Dimens.space2)
                            .sizeIn(minWidth = RankTileSize, minHeight = RankTileSize)
                            .background(hero, CornerShapes.thumbnail)
                            .padding(horizontal = Dimens.space1),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        rank.toString(),
                        style = productType.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = heroText,
                    )
                }
            }
        }
        if (showTitle) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.subtitle1,
                maxLines = titleLines,
                minLines = titleLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = CoverToTitleGap),
            )
            // Always present when shown, so cards with and without a reason keep the same height.
            if (showLabel) {
                Text(
                    text = card.label?.text().orEmpty(),
                    style = MaterialTheme.typography.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = Dimens.micro),
                )
            }
        }
    }
}

/** The loading placeholder for a [GameCard] with the same [showTitle], [titleLines], and width. */
@Composable
fun GameCardSkeleton(
    showTitle: Boolean,
    modifier: Modifier = Modifier,
    titleLines: Int = 1,
    showLabel: Boolean = true,
) {
    Column(modifier = modifier) {
        CardCoverSkeleton(aspectRatio = COVER_ASPECT_RATIO)
        if (showTitle) {
            repeat(titleLines) { line ->
                TextLineSkeleton(
                    style = MaterialTheme.typography.subtitle1,
                    widthFraction =
                        if (line ==
                            titleLines - 1
                        ) {
                            SKELETON_TITLE_FRACTION
                        } else {
                            SKELETON_FULL_LINE_FRACTION
                        },
                    modifier = if (line == 0) Modifier.padding(top = CoverToTitleGap) else Modifier,
                )
            }
            if (showLabel) {
                TextLineSkeleton(
                    style = MaterialTheme.typography.caption,
                    widthFraction = SKELETON_CAPTION_FRACTION,
                    modifier = Modifier.padding(top = Dimens.micro),
                )
            }
        }
    }
}

@Composable
internal fun GameCardLabel.text(): String =
    when (this) {
        GameCardLabel.NewRelease -> stringResource(Res.string.trending_reason_new_release)
        GameCardLabel.FullRelease -> stringResource(Res.string.trending_reason_full_release)
        GameCardLabel.Showcased -> stringResource(Res.string.trending_reason_showcased)
        is GameCardLabel.NewPlatform ->
            platform?.let { stringResource(Res.string.trending_reason_now_on_platform, it) }
                ?: stringResource(Res.string.trending_reason_new_platform)
        is GameCardLabel.ReleaseYear -> year.toString()
        GameCardLabel.ReleasesToday -> stringResource(Res.string.release_day_today)
        GameCardLabel.ReleasesTomorrow -> stringResource(Res.string.release_day_tomorrow)
        is GameCardLabel.ReleasesOn ->
            stringResource(
                when (weekday) {
                    DayOfWeek.MONDAY -> Res.string.weekday_monday
                    DayOfWeek.TUESDAY -> Res.string.weekday_tuesday
                    DayOfWeek.WEDNESDAY -> Res.string.weekday_wednesday
                    DayOfWeek.THURSDAY -> Res.string.weekday_thursday
                    DayOfWeek.FRIDAY -> Res.string.weekday_friday
                    DayOfWeek.SATURDAY -> Res.string.weekday_saturday
                    DayOfWeek.SUNDAY -> Res.string.weekday_sunday
                },
            )
    }

private val PreviewGame =
    GameCardModel(id = 1, title = "Sample game", backgroundImageUrl = "", label = GameCardLabel.NewRelease)

@Preview
@Composable
internal fun GameCardPreview() {
    BraindanceTheme {
        Row(
            modifier = Modifier.background(background).padding(Dimens.space4),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            GameCard(
                card = PreviewGame,
                onClick = {},
                showTitle = true,
                modifier = Modifier.width(Dimens.gameCardWidth),
            )
            GameCard(
                card = PreviewGame,
                onClick = {},
                showTitle = false,
                modifier = Modifier.width(Dimens.gameCardWidth),
            )
            GameCard(
                card = PreviewGame.copy(label = GameCardLabel.ReleasesOn(DayOfWeek.FRIDAY)),
                onClick = {},
                showTitle = true,
                modifier = Modifier.width(Dimens.gameCardWidth),
            )
            GameCardSkeleton(showTitle = true, modifier = Modifier.width(Dimens.gameCardWidth))
        }
    }
}
