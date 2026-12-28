// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.mascotShadow
import org.jetbrains.compose.resources.painterResource

// The ground shadow in the drawing's 240 by 240 frame: an ellipse centered at 108, 213, of 160 by 10.
private const val FRAME = 240f
private const val SHADOW_LEFT = 28f
private const val SHADOW_TOP = 208f
private const val SHADOW_WIDTH = 160f
private const val SHADOW_HEIGHT = 10f

/**
 * BD, the mascot, in a [pose] at [size]. BD shows where something is missing, waiting or new, never twice on a screen,
 * and is never the only thing that says so: screen readers skip the picture. The two themes differ only in the shadow
 * on the ground, so the drawing holds BD alone.
 */
@Composable
internal fun Mascot(
    pose: MascotPose,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val shadow = mascotShadow
    Image(
        painter = painterResource(pose.picture),
        contentDescription = null,
        modifier = modifier.size(size).drawBehind { drawGroundShadow(shadow) },
    )
}

private fun DrawScope.drawGroundShadow(color: Color) {
    val scale = size.width / FRAME
    drawOval(
        color = color,
        topLeft = Offset(SHADOW_LEFT * scale, SHADOW_TOP * scale),
        size = Size(SHADOW_WIDTH * scale, SHADOW_HEIGHT * scale),
    )
}

@Preview
@Composable
internal fun MascotPreview() {
    BraindanceTheme {
        Row(
            modifier = Modifier.background(background).padding(Dimens.space4),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            Mascot(pose = MascotPose.Still, size = 132.dp)
            Mascot(pose = MascotPose.Error, size = 132.dp)
        }
    }
}
