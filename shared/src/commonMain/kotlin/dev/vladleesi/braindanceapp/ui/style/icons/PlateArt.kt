// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import dev.vladleesi.braindanceapp.ui.style.PlateTones

/*
 * The artwork of the plate a picture box shows when its picture cannot be shown, in the design's own units: a 300 by
 * 400 cover in three versions and a 640 by 360 wide plate. The web app draws the same in FallbackPlate.tsx.
 */

const val COVER_PLATE_WIDTH = 300f
const val COVER_PLATE_HEIGHT = 400f
const val WIDE_PLATE_WIDTH = 640f
const val WIDE_PLATE_HEIGHT = 360f

/** One of the cover's versions: where its slices meet at the top and at the bottom, and its first slash. */
private class CoverVariant(
    val fills: (PlateTones) -> List<Color>,
    val top: Pair<Float, Float>,
    val bottom: Pair<Float, Float>,
    val slash: Float,
)

private val CoverVariants =
    listOf(
        CoverVariant({ listOf(it.a, it.b, it.c) }, 164.4f to 260.4f, 75.6f to 171.6f, 151.6f),
        CoverVariant({ listOf(it.b, it.c, it.a) }, 134.4f to 224.4f, 45.6f to 135.6f, 118.6f),
        CoverVariant({ listOf(it.c, it.a, it.b) }, 188.4f to 284.4f, 99.6f to 195.6f, 175.6f),
    )

/** How many versions the cover has. */
val COVER_PLATE_VARIANTS: Int get() = CoverVariants.size

/** Three slashes that lean like the slices: [width] wide, [lean] further left at the bottom, and [step] apart. */
private class Slashes(
    val top: Float,
    val bottom: Float,
    val width: Float,
    val lean: Float,
    val step: Float,
)

/** A crop mark in each corner: two strokes of [length] that meet [inset] in from the corner. */
private class CornerMarks(
    val inset: Float,
    val length: Float,
    val strokeWidth: Float,
)

private val CoverSlashes = Slashes(top = 177f, bottom = 223f, width = 9f, lean = 10.2f, step = 17f)
private val CoverMarks = CornerMarks(inset = 14f, length = 12f, strokeWidth = 2f)
private val WideSlashes = Slashes(top = 159.3f, bottom = 200.7f, width = 8.2f, lean = 9.2f, step = 15.3f)
private val WideMarks = CornerMarks(inset = 12.6f, length = 10.8f, strokeWidth = 1.8f)
private const val WIDE_FIRST_SLASH = 311.6f
private val WideTop = 270.4f to 462.4f
private val WideBottom = 190.4f to 382.4f
private const val SLASH_COUNT = 3

/** Draws the cover's [variant] in its own units. */
fun DrawScope.drawCoverPlate(
    variant: Int,
    tones: PlateTones,
) {
    val cover = CoverVariants[variant.mod(CoverVariants.size)]
    slices(COVER_PLATE_WIDTH, COVER_PLATE_HEIGHT, cover.top, cover.bottom, cover.fills(tones))
    slashes(cover.slash, CoverSlashes, tones.mark)
    cornerMarks(COVER_PLATE_WIDTH, COVER_PLATE_HEIGHT, CoverMarks, tones.mark)
}

/** Draws the wide plate in its own units. */
fun DrawScope.drawWidePlate(tones: PlateTones) {
    slices(WIDE_PLATE_WIDTH, WIDE_PLATE_HEIGHT, WideTop, WideBottom, listOf(tones.a, tones.b, tones.c))
    slashes(WIDE_FIRST_SLASH, WideSlashes, tones.mark)
    cornerMarks(WIDE_PLATE_WIDTH, WIDE_PLATE_HEIGHT, WideMarks, tones.mark)
}

private fun polygon(vararg points: Pair<Float, Float>): Path =
    Path().apply {
        points.forEachIndexed { index, (x, y) -> if (index == 0) moveTo(x, y) else lineTo(x, y) }
        close()
    }

private fun DrawScope.slices(
    width: Float,
    height: Float,
    top: Pair<Float, Float>,
    bottom: Pair<Float, Float>,
    fills: List<Color>,
) {
    drawPath(polygon(0f to 0f, top.first to 0f, bottom.first to height, 0f to height), fills[0])
    drawPath(polygon(top.first to 0f, top.second to 0f, bottom.second to height, bottom.first to height), fills[1])
    drawPath(polygon(top.second to 0f, width to 0f, width to height, bottom.second to height), fills[2])
}

private fun DrawScope.slashes(
    left: Float,
    shape: Slashes,
    color: Color,
) {
    repeat(SLASH_COUNT) { index ->
        val x = left + index * shape.step
        val right = x + shape.width
        drawPath(
            polygon(
                x to shape.top,
                right to shape.top,
                right - shape.lean to shape.bottom,
                x - shape.lean to shape.bottom,
            ),
            color,
        )
    }
}

private fun DrawScope.cornerMarks(
    width: Float,
    height: Float,
    marks: CornerMarks,
    color: Color,
) {
    val inset = marks.inset
    val length = marks.length
    val right = width - inset
    val bottom = height - inset
    val strokes =
        listOf(
            listOf(inset to inset + length, inset to inset, inset + length to inset),
            listOf(right - length to inset, right to inset, right to inset + length),
            listOf(right to bottom - length, right to bottom, right - length to bottom),
            listOf(inset + length to bottom, inset to bottom, inset to bottom - length),
        )
    for (mark in strokes) {
        val path =
            Path().apply {
                mark.forEachIndexed { index, (x, y) -> if (index == 0) moveTo(x, y) else lineTo(x, y) }
            }
        drawPath(path, color, style = Stroke(width = marks.strokeWidth))
    }
}
