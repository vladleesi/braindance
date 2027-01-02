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
 * bar: a share of the window's width within the class's limits, and never more than 58% of its height, or on a wide
 * layout than what leaves the title and the buttons on the first screen. The cover starts [over] above the band's end,
 * and a wide layout's text starts [textUnder] it.
 */
internal data class HeroScale(
    val widthClass: HeroWidthClass,
    val band: Dp,
    val over: Dp,
    val gap: Dp,
    val coverWidth: Dp,
    val titleSize: TextUnit,
    val longTitleSize: TextUnit,
) {
    val textUnder: Dp get() = gap / 2

    val compact: Boolean get() = widthClass == HeroWidthClass.Compact

    /** From 1280 dp the scores sit under the cover. A narrower window shows them after the genres. */
    val scoresUnderCover: Boolean get() = widthClass == HeroWidthClass.Large
}

private val MEDIUM_WIDTH = 600.dp
private val EXPANDED_WIDTH = 900.dp
private val LARGE_WIDTH = 1280.dp
private val SMALL_PHONE_WIDTH = 360.dp
private const val MAX_SHARE_OF_HEIGHT = 0.58f
private const val LOWEST_WIDE_BAND = 200f
private const val ROOM_UNDER_BAND = 349f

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

    fun wideBand(
        share: Float,
        low: Dp,
        high: Dp,
    ): Dp = min(band(share, low, high).value, max(LOWEST_WIDE_BAND, window.height.value - ROOM_UNDER_BAND)).dp
    return when {
        compact -> {
            val small = width < SMALL_PHONE_WIDTH
            HeroScale(
                widthClass = HeroWidthClass.Compact,
                band = band(share = 0.615f, low = 200.dp, high = 300.dp),
                over = 80.dp,
                gap = 16.dp,
                coverWidth = if (small) 96.dp else 112.dp,
                titleSize = if (small) 22.sp else 26.sp,
                longTitleSize = 20.sp,
            )
        }
        width < EXPANDED_WIDTH ->
            HeroScale(
                widthClass = HeroWidthClass.Medium,
                band = wideBand(share = 0.42f, low = 300.dp, high = 380.dp),
                over = 100.dp,
                gap = 24.dp,
                coverWidth = 150.dp,
                titleSize = 32.sp,
                longTitleSize = 26.sp,
            )
        width < LARGE_WIDTH ->
            HeroScale(
                widthClass = HeroWidthClass.Expanded,
                band = wideBand(share = 0.34f, low = 340.dp, high = 420.dp),
                over = 120.dp,
                gap = 32.dp,
                coverWidth = 180.dp,
                titleSize = 40.sp,
                longTitleSize = 32.sp,
            )
        else ->
            HeroScale(
                widthClass = HeroWidthClass.Large,
                band = wideBand(share = 0.3056f, low = 400.dp, high = 520.dp),
                over = 136.dp,
                gap = 40.dp,
                coverWidth = 204.dp,
                titleSize = 48.sp,
                longTitleSize = 40.sp,
            )
    }
}

/** The picture's box across the band, in the band's unit. */
internal data class PictureBox(
    val left: Float,
    val width: Float,
)

/** The widest the picture is drawn. Past it, it is centred with the page on both sides. */
internal val PictureMaxWidth = 1920.dp
private const val ENLARGED_AT_MOST = 2f

/**
 * Where a [picture] of so many pixels goes in a [band] measured in dp (CSS pixels on the web), by the rule the web has
 * in heroPicture.ts: it fills the band from edge to edge, up to [maxWidth], however much of it is cropped. Null, and
 * so no picture, when that would enlarge it more than twice.
 */
internal fun placeHeroPicture(
    band: Size,
    picture: Size,
    maxWidth: Float,
): PictureBox? {
    if (picture.minDimension <= 0f || band.minDimension <= 0f) return null
    val width = min(band.width, maxWidth)
    val enlarged = max(width / picture.width, band.height / picture.height)
    return if (enlarged <= ENLARGED_AT_MOST) PictureBox(left = (band.width - width) / 2, width = width) else null
}

/** How much lower the subject of a squarer screenshot is, for each 1.0 its shape is narrower than 16:9. */
private const val SUBJECT_DROP = 0.45f

/**
 * How far under a 16:9 picture's subject a squarer one's is, as a share of the height. Old games' characters stand in
 * the lower half: it is half the height of a 4:3 screenshot.
 */
internal fun subjectDrop(picture: Size): Float {
    val shape = if (picture.height > 0f) picture.width / picture.height else PICTURE_RATIO
    return if (shape > 1f && shape < PICTURE_RATIO) SUBJECT_DROP * (PICTURE_RATIO - shape) else 0f
}

/**
 * Places a cropped picture so its subject, assumed a third of the way down and centred across, sits at [targetX] and
 * [targetY] of the box, and the picture never leaves a gap in it. IGDB gives no focal point, and [drop] moves both the
 * subject and its place down (see [subjectDrop]).
 */
internal class HeroPictureAlignment(
    private val targetX: Float,
    private val targetY: Float,
    private val drop: Float = 0f,
) : Alignment {
    override fun align(
        size: IntSize,
        space: IntSize,
        layoutDirection: LayoutDirection,
    ): IntOffset =
        IntOffset(
            x = offset(size.width, space.width, targetX, SUBJECT_X),
            y = offset(size.height, space.height, targetY + drop, SUBJECT_Y + drop),
        )

    private fun offset(
        drawn: Int,
        box: Int,
        target: Float,
        subject: Float,
    ): Int = (target * box - subject * drawn).coerceIn(min(box - drawn, 0).toFloat(), 0f).roundToInt()

    override fun equals(other: Any?): Boolean =
        other is HeroPictureAlignment &&
            other.targetX == targetX &&
            other.targetY == targetY &&
            other.drop == drop

    override fun hashCode(): Int = 31 * (31 * targetX.hashCode() + targetY.hashCode()) + drop.hashCode()

    private companion object {
        const val SUBJECT_X = 0.5f
        const val SUBJECT_Y = 0.3f
    }
}
