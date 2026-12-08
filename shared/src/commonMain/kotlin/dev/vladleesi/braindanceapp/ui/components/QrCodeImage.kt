// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.brandInk
import dev.vladleesi.braindanceapp.ui.style.brandWhite
import dev.vladleesi.braindanceapp.utils.QrCode

/**
 * The code with its quiet zone is at least this wide, and each module (quiet zone included) at least [MinModuleSize]:
 * a longer link makes a denser code, which gets more room instead of smaller modules a low-resolution camera could not
 * resolve. It never grows past [MaxCodeSize], and shrinks only to fit the screen.
 */
private val MinCodeSize = 240.dp
private val MaxCodeSize = 320.dp
private val MinModuleSize = 5.dp

/** The standard's quiet zone: light modules around the code, without which scanners may not find it. */
private const val QUIET_ZONE_MODULES = 4

/** The three position markers are 7 modules wide; they are drawn as shapes, not as modules. */
private const val FINDER_MODULES = 7

/** How round a data module's free corners are, as a share of the module. Low enough that modules stay squares. */
private const val MODULE_ROUNDING = 0.3f

/** The position markers' corners, in modules: a ring 1 module thick, so the 1:1:3:1:1 proportions are kept. */
private const val FINDER_OUTER_ROUNDING = 1.8f
private const val FINDER_INNER_ROUNDING = 1.0f
private const val FINDER_CENTER_ROUNDING = 1.0f
private const val FINDER_RING = 1
private const val FINDER_CENTER_INSET = 2
private const val FINDER_CENTER_MODULES = 3

/**
 * A QR code for [content] in the brand's style: brand ink on brand white, data modules with rounded outer corners
 * where they stand alone, and rounded position markers. The code stays dark on light in every theme, since scanners
 * expect that, and keeps error correction level M with no logo in it, so every part a scanner relies on is as the
 * standard draws it. [description] is what a screen reader
 * announces, so it should say what the code is for, never the content itself.
 */
@Composable
fun QrCodeImage(
    content: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    // Content that fits no QR code (an absurdly long link) draws nothing: the setup key beside it still works.
    val code = remember(content) { QrCode.encodeOrNull(content) } ?: return
    val codeSize = qrCodeWidth(code.size)
    Canvas(
        modifier =
            modifier
                .widthIn(max = codeSize)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(CornerShapes.large)
                .background(brandWhite)
                .semantics { contentDescription = description },
    ) { drawCode(code) }
}

/** The width of a code with [modules] modules per side, quiet zone added: [MinModuleSize] per module, within limits. */
internal fun qrCodeWidth(modules: Int): Dp =
    (MinModuleSize * (modules + QUIET_ZONE_MODULES * 2)).coerceIn(MinCodeSize, MaxCodeSize)

private fun DrawScope.drawCode(code: QrCode) {
    val module = size.width / (code.size + QUIET_ZONE_MODULES * 2)
    val origin = QUIET_ZONE_MODULES * module
    val path = Path().apply { fillType = PathFillType.EvenOdd }
    addDataModules(path, code, module, origin)
    addFinder(path, origin, origin, module)
    addFinder(path, origin + (code.size - FINDER_MODULES) * module, origin, module)
    addFinder(path, origin, origin + (code.size - FINDER_MODULES) * module, module)
    drawPath(path, brandInk)
}

/** Every dark module outside the position markers; a corner rounds only where its two neighbors are light. */
private fun addDataModules(
    path: Path,
    code: QrCode,
    module: Float,
    origin: Float,
) {
    val round = module * MODULE_ROUNDING
    for (y in 0 until code.size) {
        for (x in 0 until code.size) {
            if (!code[x, y] || code.inFinder(x, y)) continue
            val up = code[x, y - 1]
            val down = code[x, y + 1]
            val left = code[x - 1, y]
            val right = code[x + 1, y]

            fun corner(
                a: Boolean,
                b: Boolean,
            ) = if (a || b) CornerRadius.Zero else CornerRadius(round)
            val left0 = origin + x * module
            val top0 = origin + y * module
            path.addRoundRect(
                RoundRect(
                    rect = Rect(left0, top0, left0 + module, top0 + module),
                    topLeft = corner(up, left),
                    topRight = corner(up, right),
                    bottomRight = corner(down, right),
                    bottomLeft = corner(down, left),
                ),
            )
        }
    }
}

/** A position marker: a rounded ring one module thick around a light ring and a dark center, as the standard has it. */
private fun addFinder(
    path: Path,
    left: Float,
    top: Float,
    module: Float,
) {
    val outer = module * FINDER_MODULES
    path.addRoundRect(
        RoundRect(Rect(left, top, left + outer, top + outer), CornerRadius(module * FINDER_OUTER_ROUNDING)),
    )
    val ring = module * FINDER_RING
    val inner = outer - 2 * ring
    path.addRoundRect(
        RoundRect(
            Rect(left + ring, top + ring, left + ring + inner, top + ring + inner),
            CornerRadius(module * FINDER_INNER_ROUNDING),
        ),
    )
    val centerLeft = left + module * FINDER_CENTER_INSET
    val centerTop = top + module * FINDER_CENTER_INSET
    val center = module * FINDER_CENTER_MODULES
    path.addRoundRect(
        RoundRect(
            Rect(centerLeft, centerTop, centerLeft + center, centerTop + center),
            CornerRadius(module * FINDER_CENTER_ROUNDING),
        ),
    )
}

/** Whether the module at ([x], [y]) belongs to one of the three position markers. */
private fun QrCode.inFinder(
    x: Int,
    y: Int,
): Boolean {
    val far = size - FINDER_MODULES
    return (x < FINDER_MODULES && y < FINDER_MODULES) ||
        (x >= far && y < FINDER_MODULES) ||
        (x < FINDER_MODULES && y >= far)
}

@Preview
@Composable
internal fun QrCodeImagePreview() {
    BraindanceTheme {
        QrCodeImage(content = "otpauth://totp/Braindance:player@example.com?secret=JBSWY3DPEHPK3PXP", description = "")
    }
}
