// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The hero scaling guide's width classes. Under 600 dp is a phone, and the others are the wide layout. */
internal enum class HeroWidthClass { Compact, Medium, Expanded, Large }

/**
 * The game hero's measures for one window, by the hero scaling guide. [band] is the picture's band under the status
 * bar: a share of the window's width within the class's limits, and never more than 58% of its height. The cover
 * starts [over] above the band's end, and on a wide layout the shade behind the title rises [fade] above its first
 * line.
 */
internal data class HeroScale(
    val widthClass: HeroWidthClass,
    val band: Dp,
    val over: Dp,
    val fade: Dp,
    val pad: Dp,
    val gap: Dp,
    val coverWidth: Dp,
    val titleSize: TextUnit,
    val longTitleSize: TextUnit,
) {
    val compact: Boolean get() = widthClass == HeroWidthClass.Compact

    /** From 1280 dp the scores sit under the cover. A narrower window shows them after the genres. */
    val scoresUnderCover: Boolean get() = widthClass == HeroWidthClass.Large
}

private val MEDIUM_WIDTH = 600.dp
private val EXPANDED_WIDTH = 900.dp
private val LARGE_WIDTH = 1280.dp
private val SMALL_PHONE_WIDTH = 360.dp
private const val MAX_SHARE_OF_HEIGHT = 0.58f

// The shape of IGDB's artworks and screenshots, 16:9.
private const val PICTURE_RATIO = 16f / 9f

/**
 * How wide the hero's picture is drawn before its sides are cropped: the window's width, or more where a tall band
 * needs more of a 16:9 picture to fill it, as on every phone. [height] is the band with the status bar.
 */
internal fun heroPictureWidth(
    windowWidth: Dp,
    height: Dp,
): Dp = max(windowWidth.value, height.value * PICTURE_RATIO).dp

/**
 * The hero's measures for a window of [window]. The screen decides whether the hero takes the phone layout, by
 * [compact], so the hero never disagrees with the rest of the screen. The width picks among the wide classes.
 */
internal fun heroScale(
    window: DpSize,
    compact: Boolean = window.width < MEDIUM_WIDTH,
): HeroScale {
    val width = window.width

    fun band(
        share: Float,
        low: Dp,
        high: Dp,
    ): Dp = min((width * share).coerceIn(low, high).value, window.height.value * MAX_SHARE_OF_HEIGHT).dp
    return when {
        compact -> {
            val small = width < SMALL_PHONE_WIDTH
            HeroScale(
                widthClass = HeroWidthClass.Compact,
                band = band(share = 0.615f, low = 200.dp, high = 300.dp),
                over = 80.dp,
                fade = 0.dp,
                pad = 16.dp,
                gap = 16.dp,
                coverWidth = if (small) 96.dp else 112.dp,
                titleSize = if (small) 22.sp else 26.sp,
                longTitleSize = 20.sp,
            )
        }
        width < EXPANDED_WIDTH ->
            HeroScale(
                widthClass = HeroWidthClass.Medium,
                band = band(share = 0.42f, low = 300.dp, high = 380.dp),
                over = 100.dp,
                fade = 80.dp,
                pad = 24.dp,
                gap = 24.dp,
                coverWidth = 150.dp,
                titleSize = 32.sp,
                longTitleSize = 26.sp,
            )
        width < LARGE_WIDTH ->
            HeroScale(
                widthClass = HeroWidthClass.Expanded,
                band = band(share = 0.34f, low = 340.dp, high = 420.dp),
                over = 120.dp,
                fade = 96.dp,
                pad = 32.dp,
                gap = 32.dp,
                coverWidth = 180.dp,
                titleSize = 40.sp,
                longTitleSize = 32.sp,
            )
        else ->
            HeroScale(
                widthClass = HeroWidthClass.Large,
                band = band(share = 0.3056f, low = 400.dp, high = 520.dp),
                over = 136.dp,
                fade = 112.dp,
                pad = 40.dp,
                gap = 40.dp,
                coverWidth = 204.dp,
                titleSize = 48.sp,
                longTitleSize = 40.sp,
            )
    }
}

/** How a picture shows in the hero's band: across its width, as a 16:9 picture at its right, or not at all. */
internal enum class PictureMode { Full, Side, None }

/** The picture's box across the band, in the band's unit, and the fades on its ends. */
internal data class PicturePlacement(
    val mode: PictureMode,
    val boxLeft: Float,
    val boxWidth: Float,
    val fadeLeft: Boolean,
    val fadeRight: Boolean,
)

/** The widest the picture is drawn: past it, it is centred and fades out at both ends. */
internal val PictureMaxWidth = 1920.dp
private const val WIDE_ASPECT = 16f / 9f
private const val SHOWN_AT_LEAST = 1f / 3f
private const val ENLARGED_AT_MOST = 1.5f

/**
 * Whether a [picture] can fill a box of [boxWidth] × [boxHeight] pixels: at least a third of it stays in view, and it
 * is never enlarged more than 1.5 times.
 */
private fun fits(
    picture: Size,
    boxWidth: Float,
    boxHeight: Float,
): Boolean {
    val pictureRatio = picture.width / picture.height
    val box = boxWidth / boxHeight
    val shown = if (pictureRatio < box) pictureRatio / box else box / pictureRatio
    return shown >= SHOWN_AT_LEAST && max(boxWidth / picture.width, boxHeight / picture.height) <= ENLARGED_AT_MOST
}

/**
 * Places a picture of [picture] pixels in a [band] measured in dp (CSS pixels on the web), as the hero scaling guide
 * does and the web's heroPicture.ts mirrors. The picture spans the band's width, up to [maxWidth], when it fits that
 * box. Otherwise a wide layout shows it as a 16:9 picture against the right edge, fading in from the left, when it
 * fits that, and otherwise the hero shows no picture. A [phone] never gets the side picture.
 */
internal fun placeHeroPicture(
    band: Size,
    picture: Size,
    phone: Boolean,
    maxWidth: Float,
): PicturePlacement {
    val width = band.width
    val fullWidth = min(width, maxWidth)
    val sideWidth = (band.height * WIDE_ASPECT).roundToInt().toFloat()
    val valid = picture.width > 0f && picture.height > 0f && band.height > 0f && width > 0f
    val mode =
        when {
            !valid -> PictureMode.None
            fits(picture, fullWidth, band.height) -> PictureMode.Full
            !phone && fits(picture, sideWidth, band.height) -> PictureMode.Side
            else -> PictureMode.None
        }
    val side = mode == PictureMode.Side
    val boxWidth = if (side) sideWidth else fullWidth
    val boxLeft = if (side) (width + fullWidth) / 2 - sideWidth else (width - fullWidth) / 2
    val wider = mode == PictureMode.Full && width > maxWidth
    return PicturePlacement(mode, boxLeft, boxWidth, fadeLeft = side || wider, fadeRight = wider)
}

/**
 * Places a cropped picture so its subject, assumed a third of the way down and centred across, sits at [targetX] and
 * [targetY] of the box, and the picture never leaves a gap in it. IGDB gives no focal point.
 */
internal class HeroPictureAlignment(
    private val targetX: Float,
    private val targetY: Float,
) : Alignment {
    override fun align(
        size: IntSize,
        space: IntSize,
        layoutDirection: LayoutDirection,
    ): IntOffset =
        IntOffset(
            x = offset(size.width, space.width, targetX, SUBJECT_X),
            y = offset(size.height, space.height, targetY, SUBJECT_Y),
        )

    private fun offset(
        drawn: Int,
        box: Int,
        target: Float,
        subject: Float,
    ): Int = (target * box - subject * drawn).coerceIn(min(box - drawn, 0).toFloat(), 0f).roundToInt()

    override fun equals(other: Any?): Boolean =
        other is HeroPictureAlignment && other.targetX == targetX && other.targetY == targetY

    override fun hashCode(): Int = 31 * targetX.hashCode() + targetY.hashCode()

    private companion object {
        const val SUBJECT_X = 0.5f
        const val SUBJECT_Y = 0.3f
    }
}
