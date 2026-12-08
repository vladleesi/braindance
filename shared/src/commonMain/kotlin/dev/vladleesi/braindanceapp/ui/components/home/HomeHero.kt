// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.navigation.routeLink
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.desktop_hero_action
import dev.vladleesi.braindanceapp.resources.desktop_hero_description
import dev.vladleesi.braindanceapp.resources.desktop_hero_title
import dev.vladleesi.braindanceapp.resources.home_hero_eyebrow
import dev.vladleesi.braindanceapp.resources.home_hero_giveaways
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.components.ButtonPalette
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.buttonTextStyle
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

// What Compose adds above and below the headline, measured against the design: desktop, then phones.
private val HeadingTrimTop = 9.dp
private val HeadingTrimBottom = 5.dp
private val HeadingTrimTopCompact = 6.dp
private val HeadingTrimBottomCompact = 3.dp
private val DesktopCover =
    CoverStackSize(width = 138.dp, height = 184.dp, stepX = 66.dp, stepY = 15.dp, box = DpSize(280.dp, 230.dp))
private val MobileCover =
    CoverStackSize(width = 94.dp, height = 126.dp, stepX = 48.dp, stepY = 12.dp, box = DpSize(190.dp, 150.dp))
private val CoverRing = 3.dp
private val HeroMinHeight = 360.dp
private val HeroSideBySideMinWidth = 560.dp
internal val HomeHeroLargeArtworkMinWidth = 760.dp
private val HeroTextMaxWidth = 440.dp

private class CoverStackSize(
    val width: Dp,
    val height: Dp,
    val stepX: Dp,
    val stepY: Dp,
    val box: DpSize,
)

/**
 * The Home hero: an Ink card with a headline, the two entry actions, and a stack of three covers. It is Ink in both
 * themes. Its covers are trending games, shown in full color and described by their titles in the shelves below, so
 * the stack is decorative.
 */
@Composable
fun HomeHero(
    covers: List<GameCardModel>,
    onExploreClick: () -> Unit,
    onGiveawaysClick: () -> Unit,
    modifier: Modifier = Modifier,
    exploreRoute: NavKey? = null,
    giveawaysRoute: NavKey? = null,
    coversLoading: Boolean = false,
) {
    val desktop = desktopLayout() != null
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
        val largeArtwork = desktop && maxWidth >= HomeHeroLargeArtworkMinWidth
        if (maxWidth >= HeroSideBySideMinWidth) {
            Row(
                modifier =
                    if (largeArtwork) {
                        Modifier.heightIn(min = HeroMinHeight).padding(Dimens.space12)
                    } else {
                        Modifier.padding(Dimens.space6)
                    },
                horizontalArrangement = Arrangement.spacedBy(if (largeArtwork) Dimens.space10 else Dimens.space6),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroText(
                    onExploreClick = onExploreClick,
                    onGiveawaysClick = onGiveawaysClick.takeIf { desktop },
                    exploreRoute = exploreRoute,
                    giveawaysRoute = giveawaysRoute,
                    modifier = Modifier.weight(1f),
                )
                CoverStack(
                    covers = covers,
                    size = if (largeArtwork) DesktopCover else MobileCover,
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
                HeroText(
                    onExploreClick = onExploreClick,
                    onGiveawaysClick = null,
                    exploreRoute = exploreRoute,
                    giveawaysRoute = giveawaysRoute,
                )
            }
        }
    }
}

@Composable
private fun HeroText(
    onExploreClick: () -> Unit,
    onGiveawaysClick: (() -> Unit)?,
    exploreRoute: NavKey?,
    giveawaysRoute: NavKey?,
    modifier: Modifier = Modifier,
) {
    val desktop = desktopLayout() != null
    val exploreModifier = if (exploreRoute == null) Modifier else Modifier.routeLink(exploreRoute)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (desktop) Dimens.space4 else Dimens.space3),
    ) {
        Text(stringResource(Res.string.home_hero_eyebrow), style = productType.meta, color = heroTextMuted)
        Text(
            text = stringResource(Res.string.desktop_hero_title),
            style = if (desktop) productType.display else productType.homeTitleMobile,
            color = heroText,
            modifier =
                Modifier
                    .trimHeading(
                        top = if (desktop) HeadingTrimTop else HeadingTrimTopCompact,
                        bottom = if (desktop) HeadingTrimBottom else HeadingTrimBottomCompact,
                    ).semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.desktop_hero_description),
            style =
                (if (desktop) productType.body else productType.bodyMobile).copy(
                    lineHeight = designLineHeight(BODY_LINE_HEIGHT),
                ),
            color = heroTextMuted,
            modifier = Modifier.widthIn(max = HeroTextMaxWidth),
        )
        if (desktop) {
            FlowRow(
                modifier = Modifier.padding(top = Dimens.space3),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
                verticalArrangement = Arrangement.spacedBy(Dimens.space3),
            ) {
                PrimaryButton(
                    text = stringResource(Res.string.desktop_hero_action),
                    onClick = onExploreClick,
                    palette = ButtonPalette.OnDarkBackground,
                    modifier = exploreModifier,
                )
                if (onGiveawaysClick != null) {
                    TonalButton(
                        onClick = onGiveawaysClick,
                        modifier = if (giveawaysRoute == null) Modifier else Modifier.routeLink(giveawaysRoute),
                        palette = ButtonPalette.OnDarkBackground,
                    ) {
                        Text(stringResource(Res.string.home_hero_giveaways), style = buttonTextStyle(FontWeight.Medium))
                    }
                }
            }
        } else {
            // The trail extends 6 dp past the button, so the full-width button leaves room for it.
            PrimaryButton(
                text = stringResource(Res.string.desktop_hero_action),
                onClick = onExploreClick,
                palette = ButtonPalette.OnDarkBackground,
                modifier = exploreModifier.fillMaxWidth().padding(top = Dimens.space2, end = Dimens.space2),
            )
        }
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
            onGiveawaysClick = {},
            modifier = Modifier.padding(Dimens.space4),
        )
    }
}
