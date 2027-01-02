// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.tan

/** The design's tag leans 12.5 degrees. */
private const val LEAN_DEGREES = 12.5
private const val DEGREES_TO_RADIANS = 0.017453292519943295

/** A parallelogram that leans right, as the design's slanted tag: the top edge shifts by the lean over the height. */
internal object ParallelogramShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val shift = size.height * tan(LEAN_DEGREES * DEGREES_TO_RADIANS).toFloat()
        val path =
            Path().apply {
                moveTo(shift, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width - shift, size.height)
                lineTo(0f, size.height)
                close()
            }
        return Outline.Generic(path)
    }
}
