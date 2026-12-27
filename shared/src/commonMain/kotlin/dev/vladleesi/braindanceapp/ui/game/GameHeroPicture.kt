// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.components.forAttempt
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest
import kotlin.math.min
import kotlin.math.roundToInt

// A phone's picture fades from Ink at the top, for the status bar and the buttons, and into Ink at the bottom,
// where the cover and the title sit.
private const val TOP_FADE_ALPHA = 0.55f
private val TopFadeHeight = 88.dp
private const val BOTTOM_FADE_START = 0.48f
private const val BOTTOM_FADE_MID = 0.8f
private const val BOTTOM_FADE_MID_ALPHA = 0.72f

// A wide layout's band ends in a 32 dp fade to Ink, under the shade behind the title, so a title taller than the
// cover's reach never ends the picture in a faint line.
private val FootFadeHeight = 32.dp

// A side picture fades in from its left over 200 dp, and a full picture wider than 1920 dp fades out over 120 dp at
// both ends.
private val SideFadeWidth = 200.dp
private val EndFadeWidth = 120.dp

// Where the picture's subject goes in its box: a little right of centre across a wide band, centred on a phone and in
// a side picture, and a third of the way down (35% on a phone).
private const val TARGET_X_WIDE = 0.6f
private const val TARGET_X_CENTRED = 0.5f
private const val TARGET_Y_WIDE = 0.3f
private const val TARGET_Y_PHONE = 0.35f

// How far the image follows the page as it scrolls: it moves at 60% of the page's speed, so it reads as further away.
private const val PARALLAX_FACTOR = 0.4f

/**
 * The game hero's picture: key art in full color in the hero's band, [height] tall under the status bar. It is
 * decorative and draws behind the hero, so the hero never changes size while the image loads. Once the file has
 * loaded it is placed by the hero scaling guide (see [placeHeroPicture]): across the band up to 1920 dp, or on a wide
 * layout as a 16:9 picture against the right edge, or not at all, which [onFits] reports so the hero can close up.
 * Until then it is drawn nowhere. On a [phone] two Ink gradients cover the band's top and bottom, and a wide band ends
 * in a short fade under the title's shade. The image moves with a parallax read only while drawing, so scrolling does
 * not recompose, and stays still when the system asks for less motion. A failed load is reported through [onError],
 * which lets the hero close up, and [attempt] asks again.
 */
@Composable
internal fun GameHeroPicture(
    imageUrl: String,
    attempt: Int,
    onError: () -> Unit,
    height: Dp,
    phone: Boolean,
    modifier: Modifier = Modifier,
    onFits: (Boolean) -> Unit = {},
    scrolledPx: () -> Int = { 0 },
) {
    val parallax = if (prefersReducedMotion()) 0f else PARALLAX_FACTOR
    val density = LocalDensity.current
    // The file's size, from its first load: a later load at another size, after the box changes, does not move it.
    var natural by remember(imageUrl) { mutableStateOf<IntSize?>(null) }
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .clipToBounds()
                .drawWithContent {
                    drawContent()
                    if (phone) drawPhoneScrim() else drawFootFade()
                },
    ) {
        val width = constraints.maxWidth.toFloat()
        val band = constraints.maxHeight.toFloat()
        val maxWidth = with(density) { PictureMaxWidth.toPx() }
        // The guide judges a file's pixels against the band in dp, as the web does in CSS pixels, so a dense screen
        // does not lose a picture it shows sharply. The box comes back in pixels.
        val placement =
            natural?.let { size ->
                val scale = density.density
                placeHeroPicture(
                    band = Size(width / scale, band / scale),
                    picture = Size(size.width.toFloat(), size.height.toFloat()),
                    phone = phone,
                    maxWidth = PictureMaxWidth.value,
                ).let { it.copy(boxLeft = it.boxLeft * scale, boxWidth = it.boxWidth * scale) }
            }
        val placed = placement != null && placement.mode != PictureMode.None
        LaunchedEffect(placement?.mode) {
            if (placement != null) onFits(placement.mode != PictureMode.None)
        }
        // Until the file has loaded, its box spans the band as most pictures do.
        val boxLeft = placement?.boxLeft ?: ((width - min(width, maxWidth)) / 2)
        val boxWidth = placement?.boxWidth ?: min(width, maxWidth)
        val fadeLeft = placement?.fadeLeft == true
        val fadeRight = placement?.fadeRight == true
        val side = placement?.mode == PictureMode.Side
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(boxLeft.roundToInt(), 0) }
                    .width(with(density) { boxWidth.toDp() })
                    .fillMaxHeight()
                    .clipToBounds()
                    .drawWithContent {
                        if (!placed) return@drawWithContent
                        drawContent()
                        if (fadeLeft) drawLeftFade((if (side) SideFadeWidth else EndFadeWidth).toPx())
                        if (fadeRight) drawRightFade(EndFadeWidth.toPx())
                    },
        ) {
            AsyncImage(
                model = rememberCachedImageRequest(data = imageUrl, memoryCacheKey = null).forAttempt(attempt),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment =
                    HeroPictureAlignment(
                        targetX = if (phone || side) TARGET_X_CENTRED else TARGET_X_WIDE,
                        targetY = if (phone) TARGET_Y_PHONE else TARGET_Y_WIDE,
                    ),
                onSuccess = { success ->
                    if (natural == null) natural = IntSize(success.result.image.width, success.result.image.height)
                },
                onError = { onError() },
                // Shifted while drawing, without a layer of its own, so it also follows the band's size at once.
                modifier =
                    Modifier.fillMaxSize().drawWithContent {
                        translate(top = scrolledPx() * parallax) { this@drawWithContent.drawContent() }
                    },
            )
        }
    }
}

/** The picture's left [fade] from Ink. */
private fun DrawScope.drawLeftFade(fade: Float) {
    drawRect(
        Brush.horizontalGradient(0f to hero, 1f to hero.copy(alpha = 0f), endX = fade),
        size = Size(fade, size.height),
    )
}

/** The picture's right [fade] into Ink. */
private fun DrawScope.drawRightFade(fade: Float) {
    drawRect(
        Brush.horizontalGradient(
            0f to hero.copy(alpha = 0f),
            1f to hero,
            startX = size.width - fade,
            endX = size.width,
        ),
        topLeft = Offset(size.width - fade, 0f),
        size = Size(fade, size.height),
    )
}

/** A phone's band: Ink fading out at the top, for the status bar and the buttons, and into Ink at the bottom. */
private fun DrawScope.drawPhoneScrim() {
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
    )
}

/** A wide band's foot: its last [FootFadeHeight] fade to Ink. */
private fun DrawScope.drawFootFade() {
    val fade = FootFadeHeight.toPx()
    drawRect(
        Brush.verticalGradient(
            0f to hero.copy(alpha = 0f),
            1f to hero,
            startY = size.height - fade,
            endY = size.height,
        ),
        topLeft = Offset(0f, size.height - fade),
        size = Size(size.width, fade),
    )
}

@Preview
@Composable
internal fun GameHeroPicturePreview() {
    BraindanceTheme {
        Box(Modifier.background(hero)) {
            GameHeroPicture(imageUrl = "", attempt = 0, onError = {}, height = 240.dp, phone = true)
        }
    }
}
