// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.desktop_hero_action
import dev.vladleesi.braindanceapp.resources.desktop_hero_description
import dev.vladleesi.braindanceapp.resources.desktop_hero_title
import dev.vladleesi.braindanceapp.resources.home_hero_eyebrow
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.components.ButtonPalette
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.forAttempt
import dev.vladleesi.braindanceapp.ui.components.rememberCoverRetries
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.LocalAppColors
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.utils.designLineHeight
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest
import dev.vladleesi.braindanceapp.utils.shimmerEffect
import dev.vladleesi.braindanceapp.utils.trimHeading
import org.jetbrains.compose.resources.stringResource

private const val BODY_LINE_HEIGHT = 1.6f

private const val COVER_COUNT = 3

// What Compose adds above and below the headline, measured against the design.
private val HeadingTrimTop = 6.dp
private val HeadingTrimBottom = 3.dp
private val MobileCover =
    CoverStackSize(width = 94.dp, height = 126.dp, stepX = 48.dp, stepY = 12.dp, box = DpSize(190.dp, 150.dp))
private val CoverRing = 3.dp
private val HeroSideBySideMinWidth = 560.dp
private val HeroTextMaxWidth = 440.dp

private class CoverStackSize(
    val width: Dp,
    val height: Dp,
    val stepX: Dp,
    val stepY: Dp,
    val box: DpSize,
)

/**
 * The Home hero: an Ink card with a headline, the action that opens Discover, and a stack of three covers. It is Ink
 * in both themes. Its covers are trending games, shown in full color and described by their titles in the shelves
 * below, so the stack is decorative.
 */
@Composable
fun HomeHero(
    covers: List<GameCardModel>,
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier,
    coversLoading: Boolean = false,
) {
    // Ink on the canvas has no edge in the dark theme, so the card gets a hairline of the surface color there.
    val edge = if (LocalAppColors.current.isLight) hero else surface
    BoxWithConstraints(
        contentAlignment = Alignment.CenterStart,
        modifier =
            modifier
                .fillMaxWidth()
                .clip(CornerShapes.large)
                .background(hero)
                .border(Dimens.one, edge, CornerShapes.large),
    ) {
        if (maxWidth >= HeroSideBySideMinWidth) {
            Row(
                modifier = Modifier.padding(Dimens.space6),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space6),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroText(
                    onExploreClick = onExploreClick,
                    modifier = Modifier.weight(1f),
                )
                CoverStack(
                    covers = covers,
                    size = MobileCover,
                    loading = coversLoading,
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = Dimens.space5, vertical = Dimens.space6),
                verticalArrangement = Arrangement.spacedBy(Dimens.space3),
            ) {
                CoverStack(
                    covers = covers,
                    size = MobileCover,
                    loading = coversLoading,
                    modifier = Modifier.padding(bottom = Dimens.space2),
                )
                HeroText(onExploreClick = onExploreClick)
            }
        }
    }
}

@Composable
private fun HeroText(
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        Text(stringResource(Res.string.home_hero_eyebrow), style = productType.meta, color = heroTextMuted)
        Text(
            text = stringResource(Res.string.desktop_hero_title),
            style = productType.homeTitleMobile,
            color = heroText,
            modifier =
                Modifier
                    .trimHeading(
                        top = HeadingTrimTop,
                        bottom = HeadingTrimBottom,
                    ).semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.desktop_hero_description),
            style =
                productType.bodyMobile.copy(
                    lineHeight = designLineHeight(BODY_LINE_HEIGHT),
                ),
            color = heroTextMuted,
            modifier = Modifier.widthIn(max = HeroTextMaxWidth),
        )
        // The trail extends 6 dp past the button, so the full-width button leaves room for it.
        PrimaryButton(
            text = stringResource(Res.string.desktop_hero_action),
            onClick = onExploreClick,
            palette = ButtonPalette.OnDarkBackground,
            modifier = Modifier.fillMaxWidth().padding(top = Dimens.space2, end = Dimens.space2),
        )
    }
}

/** Up to three covers, each one lower and further right than the one in front of it, ringed in Ink. */
@Composable
private fun CoverStack(
    covers: List<GameCardModel>,
    size: CoverStackSize,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    val shown = covers.take(COVER_COUNT)
    val count = if (loading) COVER_COUNT else shown.size
    val animate = !prefersReducedMotion()
    // Keep the artwork's footprint when the feed or image requests reload.
    Box(modifier = modifier.size(size.box)) {
        // The first game is in front, so the last one is drawn first.
        for (index in count - 1 downTo 0) {
            Box(
                modifier =
                    Modifier
                        .offset(x = size.stepX * index - CoverRing, y = size.stepY * index - CoverRing)
                        .size(size.width + CoverRing * 2, size.height + CoverRing * 2)
                        .background(hero, RoundedCornerShape(Dimens.radiusMd + CoverRing))
                        .padding(CoverRing),
            ) {
                val cover = shown.getOrNull(index)
                val url = cover?.backgroundImageUrl.orEmpty()
                var imageLoading by remember(url) { mutableStateOf(url.isNotBlank()) }
                val retries = rememberCoverRetries(url)
                val artwork = Modifier.size(size.width, size.height).clip(CornerShapes.small).background(heroControl)
                val artworkModifier =
                    if (animate && (loading || imageLoading)) artwork.shimmerEffect() else artwork
                if (cover == null || url.isBlank()) {
                    Box(artworkModifier)
                } else {
                    AsyncImage(
                        model =
                            rememberCachedImageRequest(data = url, memoryCacheKey = "hh-${cover.id}")
                                .forAttempt(retries.attempt),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onLoading = { imageLoading = true },
                        onSuccess = { imageLoading = false },
                        onError = {
                            imageLoading = false
                            retries.onError()
                        },
                        modifier = artworkModifier,
                    )
                }
            }
        }
    }
}

@Preview
@Composable
internal fun HomeHeroPreview() {
    BraindanceTheme {
        HomeHero(
            covers = emptyList(),
            onExploreClick = {},
            modifier = Modifier.padding(Dimens.space4),
        )
    }
}
