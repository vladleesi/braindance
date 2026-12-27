// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.brandTrail

/** Flat, evenly offset copies, drawn from the last color back to the first. */
internal fun Modifier.echoTrail(
    step: Dp,
    radius: Dp,
    visible: Boolean = true,
): Modifier =
    if (!visible) {
        this
    } else {
        drawBehind {
            val corner = CornerRadius(radius.toPx().coerceAtMost(size.minDimension / 2))
            brandTrail.indices.reversed().forEach { index ->
                val offset = step.toPx() * (index + 1)
                drawRoundRect(brandTrail[index], Offset(offset, offset), size, corner)
            }
        }
    }

@Composable
internal fun Modifier.echoMovement(shift: Dp): Modifier {
    val reduceMotion = prefersReducedMotion()
    val offset by animateDpAsState(
        targetValue = if (reduceMotion) 0.dp else shift,
        animationSpec = if (reduceMotion) snap() else tween(Dimens.MOTION_MILLIS),
        label = "Trail movement",
    )
    return graphicsLayer {
        translationX = offset.toPx()
        translationY = offset.toPx()
    }
}
