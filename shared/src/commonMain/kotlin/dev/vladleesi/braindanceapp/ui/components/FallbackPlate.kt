// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.vladleesi.braindanceapp.ui.style.LocalAppColors
import dev.vladleesi.braindanceapp.ui.style.icons.COVER_PLATE_HEIGHT
import dev.vladleesi.braindanceapp.ui.style.icons.COVER_PLATE_VARIANTS
import dev.vladleesi.braindanceapp.ui.style.icons.COVER_PLATE_WIDTH
import dev.vladleesi.braindanceapp.ui.style.icons.WIDE_PLATE_HEIGHT
import dev.vladleesi.braindanceapp.ui.style.icons.WIDE_PLATE_WIDTH
import dev.vladleesi.braindanceapp.ui.style.icons.drawCoverPlate
import dev.vladleesi.braindanceapp.ui.style.icons.drawWidePlate
import dev.vladleesi.braindanceapp.ui.style.plateTonesDark
import dev.vladleesi.braindanceapp.ui.style.plateTonesLight
import kotlin.math.max

/** At most this many trailing digits of a key pick the version, so a long key never overflows. */
private const val SEED_DIGITS = 6

/** The digits of a key that names a game, such as `gct-1942`, or a sum of its characters otherwise. */
private fun seedOf(key: String): Int {
    val digits = Regex("\\d+").find(key)?.value
    return digits?.takeLast(SEED_DIGITS)?.toInt() ?: key.sumOf { it.code }
}

/**
 * Which of the cover's versions [key] gets: always the same one, and the same one the web app gives it, so a row of
 * failures is not a row of copies.
 */
internal fun plateVariant(key: String): Int = seedOf(key) % COVER_PLATE_VARIANTS

/**
 * What a picture box shows when its picture cannot be shown: an unprinted plate of three leaning slices in quiet
 * tones, three slashes, and a crop mark in each corner. It fills the box, so nothing moves, and has no colour, which
 * belongs to real covers. A [wide] plate is 16:9, for giveaway and event art, and a cover's is 3:4 in one of three
 * versions picked by [seed]. [onInk] keeps the dark tones in both themes, for the Ink hero. It is not a loading state.
 *
 * [contentDescription] is the picture's text, which the plate keeps. Null leaves it to decoration.
 */
@Composable
internal fun FallbackPlate(
    seed: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    onInk: Boolean = false,
) {
    val onDarkGround = onInk || !LocalAppColors.current.isLight
    val tones = if (onDarkGround) plateTonesDark else plateTonesLight
    val described =
        if (contentDescription.isNullOrBlank()) {
            modifier
        } else {
            modifier.semantics { this.contentDescription = contentDescription }
        }
    Canvas(described) {
        if (wide) {
            drawSliced(WIDE_PLATE_WIDTH, WIDE_PLATE_HEIGHT) { drawWidePlate(tones) }
        } else {
            drawSliced(COVER_PLATE_WIDTH, COVER_PLATE_HEIGHT) { drawCoverPlate(plateVariant(seed), tones) }
        }
    }
}

/** Draws art made at [width] by [height] over the whole box, centered and cropped, as SVG's `xMidYMid slice`. */
private inline fun DrawScope.drawSliced(
    width: Float,
    height: Float,
    crossinline art: DrawScope.() -> Unit,
) {
    val scale = max(size.width / width, size.height / height)
    clipRect {
        translate((size.width - width * scale) / 2f, (size.height - height * scale) / 2f) {
            withTransform({ scale(scale, scale, pivot = Offset.Zero) }) { art() }
        }
    }
}
