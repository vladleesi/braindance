// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
// where the cover and the title sit.
private const val TOP_FADE_ALPHA = 0.55f
private val TopFadeHeight = 88.dp
private const val BOTTOM_FADE_START = 0.48f
private const val BOTTOM_FADE_MID = 0.8f
private const val BOTTOM_FADE_MID_ALPHA = 0.72f

// A tablet's picture fades into Ink on its left, where the cover and the title sit, and at its foot, as the web draws
// it: from Ink at the left edge to clear at 70% of the width, and from clear at half the height to Ink at the foot.
// Both follow a smoothstep curve sampled every tenth of the way, so neither starts or ends in a visible line.
private const val SIDE_FADE_END = 0.7f
private const val FOOT_FADE_START = 0.5f
private const val FADE_SAMPLES = 10

// Smoothstep is 3t² - 2t³: it leaves and reaches its ends with no slope, so a fade has no edge where it starts
// or stops.
private const val SMOOTHSTEP_SQUARE = 3f
private const val SMOOTHSTEP_CUBE = 2f

private fun smoothstep(t: Float): Float = t * t * (SMOOTHSTEP_SQUARE - SMOOTHSTEP_CUBE * t)

/** Stops from [from] to [to] (fractions of the brush), with Ink's alpha rising along a smoothstep curve. */
private fun smoothFade(
    from: Float,
    to: Float,
): Array<Pair<Float, Color>> =
    Array(FADE_SAMPLES + 1) { step ->
        val t = step.toFloat() / FADE_SAMPLES
        (from + (to - from) * t) to hero.copy(alpha = smoothstep(t))
    }

private val SideFade = smoothFade(from = SIDE_FADE_END, to = 0f).reversedArray()
private val FootFade = smoothFade(from = FOOT_FADE_START, to = 1f)

// A tablet shows the whole picture in a screenshot's 16:9.
private const val WIDE_ASPECT = 16f / 9f

// The art is anchored a quarter of the way down, which keeps faces in view when the top and bottom are cropped.
private val PictureAlignment = BiasAlignment(horizontalBias = 0.4f, verticalBias = -0.5f)

// How far the image follows the page as it scrolls: it moves at 60% of the page's speed, so it reads as further away.
private const val PARALLAX_FACTOR = 0.4f

/**
 * The game hero's picture: key art in full color at the top edge of the screen. It is decorative and draws behind the
 * hero, so the hero never changes size while the image loads. On a phone it spans the width, [height] tall, and two
 * Ink gradients cover its top and bottom. On a tablet ([wide]) the caller sizes it to the hero with [modifier] and
 * [height] is unused: the whole picture shows in 16:9 at the hero's height against its right edge, or across the full
 * width when the hero is too narrow for that, and fades into Ink on its left and at its foot. The image moves with a
 * parallax read only while drawing, so scrolling does not recompose, and stays still when the system asks for less
 * motion. A failed load is reported through [onError], which lets the hero close up, and [attempt] asks again.
 */
@Composable
internal fun GameHeroPicture(
    imageUrl: String,
    attempt: Int,
    onError: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    scrolledPx: () -> Int = { 0 },
) {
    val parallax = if (prefersReducedMotion()) 0f else PARALLAX_FACTOR
    val art =
        @Composable { artModifier: Modifier ->
            AsyncImage(
                model = rememberCachedImageRequest(data = imageUrl, memoryCacheKey = null).forAttempt(attempt),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = PictureAlignment,
                onError = { onError() },
                // Shifted while drawing, without a layer of its own, so it also follows the hero's size at once.
                modifier =
                    artModifier.drawWithContent {
                        translate(top = scrolledPx() * parallax) { this@drawWithContent.drawContent() }
                    },
            )
        }
    if (wide) {
        Box(modifier = modifier, contentAlignment = Alignment.TopEnd) {
            Box(
                modifier =
                    Modifier
                        .fillMaxHeight()
                        .aspectRatio(WIDE_ASPECT, matchHeightConstraintsFirst = true)
                        .clipToBounds()
                        .drawWithContent {
                            drawContent()
                            drawRect(Brush.horizontalGradient(*SideFade))
                            drawRect(Brush.verticalGradient(*FootFade))
                        },
            ) {
                art(Modifier.fillMaxSize())
            }
        }
        return
    }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .clipToBounds()
                .drawWithContent {
                    drawContent()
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
        art(Modifier.fillMaxWidth().height(height))
    }
}

@Preview
@Composable
internal fun GameHeroPicturePreview() {
    BraindanceTheme {
        Box(Modifier.background(hero)) {
            GameHeroPicture(imageUrl = "", attempt = 0, onError = {}, height = 240.dp)
        }
    }
}
