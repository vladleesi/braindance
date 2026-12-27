// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest

// The hero is Ink in both themes and the art stays in full color under the scrim. Wide layouts fade left to right, so
// the text column is solid and the art shows on the right. Phones fade top to bottom over the art's first 280 dp.
private const val WIDE_MID_STOP = 0.38f
private const val WIDE_MID_ALPHA = 0.9f
private const val WIDE_END_ALPHA = 0.45f
private const val COMPACT_TOP_ALPHA = 0.3f
private const val COMPACT_MID_ALPHA = 0.75f
private val CompactArtHeight = 280.dp
private const val COMPACT_MID_STOP = 150f / 270f
private const val COMPACT_SOLID_STOP = 270f / 280f

private val WideScrim =
    Brush.horizontalGradient(
        0f to hero,
        WIDE_MID_STOP to hero.copy(alpha = WIDE_MID_ALPHA),
        1f to hero.copy(alpha = WIDE_END_ALPHA),
    )

private val CompactScrim =
    Brush.verticalGradient(
        0f to hero.copy(alpha = COMPACT_TOP_ALPHA),
        COMPACT_MID_STOP to hero.copy(alpha = COMPACT_MID_ALPHA),
        COMPACT_SOLID_STOP to hero,
        1f to hero,
    )

// Wide windows crop the image's top and bottom: anchoring it a quarter of the way down keeps faces in view. Phones crop
// the sides instead, so the anchor does not change them.
private val BackdropAlignment = BiasAlignment(horizontalBias = 0.4f, verticalBias = -0.5f)

// How far the image follows the page as it scrolls: it moves at 60% of the page's speed, so it reads as further away.
private const val PARALLAX_FACTOR = 0.4f

/**
 * The hero's background: Ink, with key art or a screenshot in full color under an Ink scrim when [imageUrl] is set.
 * It is decorative and draws behind the hero, so the hero never changes size while the image loads. There is no blur:
 * the scrim is one cached gradient, so scrolling never re-renders an effect.
 *
 * [scrolledPx] is how far the page has scrolled past the hero's top. The image moves with a parallax, read only while
 * drawing so scrolling does not recompose, and stays still when the system asks for less motion. [compact] fades the
 * scrim top to bottom over a short band of art, for phones.
 */
@Composable
fun HeroBackdrop(
    imageUrl: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    scrolledPx: () -> Int = { 0 },
) {
    Box(modifier = modifier.background(hero)) {
        if (imageUrl == null) return@Box
        val parallax = if (prefersReducedMotion()) 0f else PARALLAX_FACTOR
        val scrim = remember(compact) { if (compact) CompactScrim else WideScrim }
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .then(if (compact) Modifier.fillMaxWidth().height(CompactArtHeight) else Modifier.fillMaxSize())
                    .clipToBounds()
                    .drawWithContent {
                        drawContent()
                        drawRect(scrim)
                    },
        ) {
            AsyncImage(
                model = rememberCachedImageRequest(data = imageUrl, memoryCacheKey = null),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BackdropAlignment,
                // Shifted while drawing, without a layer of its own, so it also follows the hero's size at once.
                modifier =
                    Modifier.fillMaxSize().drawWithContent {
                        translate(top = scrolledPx() * parallax) { this@drawWithContent.drawContent() }
                    },
            )
        }
    }
}

@Preview
@Composable
internal fun HeroBackdropPreview() {
    BraindanceTheme {
        HeroBackdrop(imageUrl = null, modifier = Modifier.fillMaxWidth().height(240.dp))
    }
}
