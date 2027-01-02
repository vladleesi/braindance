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
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.LocalAppColors
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.brandInk
import dev.vladleesi.braindanceapp.ui.style.canvas
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.utils.rememberCachedImageRequest
import kotlin.math.min
import kotlin.math.roundToInt

// The status bar's light icons stay readable on bright art: Ink fades out over the bar and a little past it.
private const val STATUS_SHADE_ALPHA = 0.55f
private val StatusShadeBelowBar = 16.dp

// Where the picture's subject goes in its box: a little right of centre across a wide band, centred on a phone,
// and a third of the way down (35% on a phone).
private const val TARGET_X_WIDE = 0.6f
private const val TARGET_X_CENTRED = 0.5f
private const val TARGET_Y_WIDE = 0.3f
private const val TARGET_Y_PHONE = 0.35f

// How far the image follows the page as it scrolls: it moves at 60% of the page's speed, so it reads as further away.
private const val PARALLAX_FACTOR = 0.4f

/**
 * The game hero's picture: key art in full color on a plate with hard edges, [height] tall from the window's top. It is
 * decorative and draws behind the hero, so the hero never changes size while the image loads. Nothing lies on it but
 * the cover, the two round buttons, and a short shade behind the status bar's icons. Once the file has loaded,
 * [placeHeroPicture] says whether it can fill the plate, which [onFits] reports so the hero can close up. The image
 * moves with a parallax read only while drawing, so scrolling does not recompose, and stays still when the system asks
 * for less motion. A failed load is reported through [onError], which lets the hero close up, and [attempt] asks again.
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
    val statusShade = Dimens.statusBarInsets + StatusShadeBelowBar
    // The file's size, from its first load: a later load at another size, after the box changes, does not move it.
    var natural by remember(imageUrl) { mutableStateOf<IntSize?>(null) }
    var shown by remember(imageUrl) { mutableStateOf(true) }
    // While the file loads, a plate shows where it will be. The dark theme's is the page's own color, as on the web.
    val plate = if (LocalAppColors.current.isLight) control else background
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .clipToBounds()
                .drawWithContent {
                    // A picture that does not fit leaves nothing behind, though its band is still measured.
                    if (shown) {
                        drawRect(plate)
                        drawContent()
                        drawStatusShade(statusShade)
                    }
                },
    ) {
        val width = constraints.maxWidth.toFloat()
        val band = constraints.maxHeight.toFloat()
        val maxWidth = with(density) { PictureMaxWidth.toPx() }
        // The guide judges a file's pixels against the band in dp, as the web does in CSS pixels, so a dense screen
        // does not lose a picture it shows sharply. The box comes back in pixels.
        val box =
            natural?.let { size ->
                val scale = density.density
                placeHeroPicture(
                    band = Size(width / scale, band / scale),
                    picture = Size(size.width.toFloat(), size.height.toFloat()),
                    maxWidth = PictureMaxWidth.value,
                )?.let { PictureBox(it.left * scale, it.width * scale) }
            }
        val judged = natural != null
        LaunchedEffect(judged, box != null) {
            shown = !judged || box != null
            if (judged) onFits(box != null)
        }
        // Until the file has loaded, its box spans the band as most pictures do.
        val boxWidth = box?.width ?: min(width, maxWidth)
        val boxLeft = box?.left ?: ((width - boxWidth) / 2)
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(boxLeft.roundToInt(), 0) }
                    .width(with(density) { boxWidth.toDp() })
                    .fillMaxHeight()
                    .clipToBounds()
                    .drawWithContent { if (box != null) drawContent() },
        ) {
            AsyncImage(
                model = rememberCachedImageRequest(data = imageUrl, memoryCacheKey = null).forAttempt(attempt),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment =
                    HeroPictureAlignment(
                        targetX = if (phone) TARGET_X_CENTRED else TARGET_X_WIDE,
                        targetY = if (phone) TARGET_Y_PHONE else TARGET_Y_WIDE,
                        drop = natural?.let { subjectDrop(Size(it.width.toFloat(), it.height.toFloat())) } ?: 0f,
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

/** Ink fading out over the top [height], behind the status bar's icons. */
private fun DrawScope.drawStatusShade(height: Dp) {
    val end = height.toPx()
    drawRect(
        Brush.verticalGradient(
            0f to brandInk.copy(alpha = STATUS_SHADE_ALPHA),
            1f to brandInk.copy(alpha = 0f),
            endY = end,
        ),
        size = Size(size.width, end),
    )
}

@Preview
@Composable
internal fun GameHeroPicturePreview() {
    BraindanceTheme {
        Box(Modifier.background(canvas)) {
            GameHeroPicture(imageUrl = "", attempt = 0, onError = {}, height = 240.dp, phone = true)
        }
    }
}
