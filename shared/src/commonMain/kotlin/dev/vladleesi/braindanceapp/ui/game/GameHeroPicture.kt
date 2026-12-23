// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.components.forAttempt
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest

// A phone's picture fades from Ink at the top, for the status bar and the buttons, and into Ink at the bottom,
// where the cover and the title sit. A tablet's picture is clear: its fade is drawn behind the title block instead.
private const val TOP_FADE_ALPHA = 0.55f
private val TopFadeHeight = 88.dp
private const val BOTTOM_FADE_START = 0.48f
private const val BOTTOM_FADE_MID = 0.8f
private const val BOTTOM_FADE_MID_ALPHA = 0.72f

// The art is anchored a quarter of the way down, which keeps faces in view when the top and bottom are cropped.
private val PictureAlignment = BiasAlignment(horizontalBias = 0.4f, verticalBias = -0.5f)

// How far the image follows the page as it scrolls: it moves at 60% of the page's speed, so it reads as further away.
private const val PARALLAX_FACTOR = 0.4f

/**
 * The game hero's picture: key art in full color across the top, [height] tall, at the top edge of the screen. It is
 * decorative and draws behind the hero, so the hero never changes size while the image loads. On a phone ([fade]) two
 * Ink gradients cover its top and bottom. The image moves with a parallax read only while drawing, so scrolling does
 * not recompose, and stays still when the system asks for less motion. A failed load is reported through [onError],
 * which lets the hero close up, and [attempt] asks again.
 */
@Composable
internal fun GameHeroPicture(
    imageUrl: String,
    attempt: Int,
    onError: () -> Unit,
    height: Dp,
    fade: Boolean,
    modifier: Modifier = Modifier,
    scrolledPx: () -> Int = { 0 },
) {
    val parallax = if (prefersReducedMotion()) 0f else PARALLAX_FACTOR
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .clipToBounds()
                .drawWithContent {
                    drawContent()
                    if (!fade) return@drawWithContent
                    val topEnd = TopFadeHeight.toPx() / size.height
                    drawRect(
                        Brush.verticalGradient(
                            0f to hero.copy(alpha = TOP_FADE_ALPHA),
                            topEnd to hero.copy(alpha = 0f),
                        ),
                    )
                    drawRect(
                        Brush.verticalGradient(
                            BOTTOM_FADE_START to hero.copy(alpha = 0f),
                            BOTTOM_FADE_MID to hero.copy(alpha = BOTTOM_FADE_MID_ALPHA),
                            1f to hero,
                        ),
                        topLeft = Offset.Zero,
                    )
                },
    ) {
        AsyncImage(
            model = rememberCachedImageRequest(data = imageUrl, memoryCacheKey = null).forAttempt(attempt),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = PictureAlignment,
            onError = { onError() },
            // Shifted while drawing, without a layer of its own, so it also follows the hero's size at once.
            modifier =
                Modifier.fillMaxSize().drawWithContent {
                    translate(top = scrolledPx() * parallax) { this@drawWithContent.drawContent() }
                },
        )
    }
}

@Preview
@Composable
internal fun GameHeroPicturePreview() {
    BraindanceTheme {
        Box(Modifier.background(hero)) {
            GameHeroPicture(imageUrl = "", attempt = 0, onError = {}, height = 240.dp, fade = true)
        }
    }
}
