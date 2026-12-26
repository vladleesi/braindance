// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import dev.vladleesi.braindanceapp.ui.style.LocalAppColors
import kotlinx.coroutines.launch

private const val SHIMMER_DURATION = 1500
private const val SHIMMER_START_WIDTH_FRACTION = -2f
private const val SHIMMER_END_WIDTH_FRACTION = 2f

// A text placeholder's bar leaves this share of its line's height free above and below, so lines read as lines.
private const val LINE_INSET_FRACTION = 0.2f

private fun shimmerBrush(
    progress: Float,
    size: Size,
    colors: List<Color>,
): Brush {
    val startOffsetX = progress * size.width
    return Brush.linearGradient(
        colors = colors,
        start = Offset(startOffsetX, 0f),
        end = Offset(startOffsetX + size.width, size.height),
    )
}

/**
 * The shimmer's animation and colors, for the nodes below. The band's position moves while the node is attached,
 * and each frame only invalidates drawing, so a placeholder redraws without recomposition. The colors come from the
 * theme: a lighter band passing over the control color. They are read while drawing, so a theme change shows on the
 * next draw without a new node.
 */
private abstract class ShimmerNode :
    Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {
    private var progress = SHIMMER_START_WIDTH_FRACTION
    private var base = Color.Unspecified
    private var highlight = Color.Unspecified
    private var colors = emptyList<Color>()

    // Starts from the left each time the node is attached. It runs on the frame clock, so it pauses while the app is
    // hidden and follows a test's clock. With an animator duration scale of 0 the animation ends at its target, which
    // draws the plain control color. If the scale later becomes non-zero, a placeholder that stays attached stays
    // still until it is attached again. The old infinite transition resumed.
    override fun onAttach() {
        progress = SHIMMER_START_WIDTH_FRACTION
        coroutineScope.launch {
            animate(
                initialValue = SHIMMER_START_WIDTH_FRACTION,
                targetValue = SHIMMER_END_WIDTH_FRACTION,
                animationSpec = infiniteRepeatable(animation = tween(SHIMMER_DURATION)),
            ) { value, _ ->
                progress = value
                invalidateDraw()
            }
        }
    }

    protected fun ContentDrawScope.currentBrush(): Brush {
        val palette = currentValueOf(LocalAppColors)
        if (palette.secondary != base || palette.shimmer != highlight) {
            base = palette.secondary
            highlight = palette.shimmer
            colors = listOf(base, highlight, base)
        }
        return shimmerBrush(progress, size, colors)
    }
}

/** Draws the shimmer over the whole element, behind its content. */
fun Modifier.shimmerEffect(): Modifier = this then ShimmerRectElement

private object ShimmerRectElement : ModifierNodeElement<ShimmerRectNode>() {
    override fun create() = ShimmerRectNode()

    override fun update(node: ShimmerRectNode) = Unit

    override fun hashCode() = SHIMMER_RECT_HASH

    override fun equals(other: Any?) = other === this

    override fun InspectorInfo.inspectableProperties() {
        name = "shimmerEffect"
    }
}

private const val SHIMMER_RECT_HASH = 17

private class ShimmerRectNode : ShimmerNode() {
    override fun ContentDrawScope.draw() {
        drawRect(brush = currentBrush())
        drawContent()
    }
}

internal fun Modifier.placeholderSemantics(): Modifier =
    clearAndSetSemantics {
        hideFromAccessibility()
        // Compose Web updates these DOM attributes only when the properties are present.
        text = AnnotatedString("")
        contentDescription = ""
    }

/**
 * While [visible], draws a shimmer in [shape] in place of this element, which keeps its size: a placeholder made from
 * the real component lines up with it exactly, so nothing moves when the content arrives. The content is neither drawn
 * nor read by screen readers. Use it on elements that do not respond to input, as the content stays laid out.
 */
fun Modifier.placeholder(
    visible: Boolean,
    shape: Shape,
): Modifier =
    if (visible) {
        placeholderSemantics().clip(shape).shimmerEffect().drawWithContent {}
    } else {
        this
    }

/**
 * While [visible], draws a shimmering bar over each line of a text laid out as [layout] instead of the text, each as
 * long as its line. The text keeps its size, so the placeholder matches its line count and height exactly.
 */
fun Modifier.textPlaceholder(
    visible: Boolean,
    layout: () -> TextLayoutResult?,
): Modifier = if (visible) placeholderSemantics() then TextShimmerElement(layout) else this

private data class TextShimmerElement(
    val layout: () -> TextLayoutResult?,
) : ModifierNodeElement<TextShimmerNode>() {
    override fun create() = TextShimmerNode(layout)

    override fun update(node: TextShimmerNode) {
        node.layout = layout
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "textPlaceholder"
    }
}

// Draws no content: the text stays laid out but is not shown.
private class TextShimmerNode(
    var layout: () -> TextLayoutResult?,
) : ShimmerNode() {
    override fun ContentDrawScope.draw() {
        val text = layout() ?: return
        val brush = currentBrush()
        for (line in 0 until text.lineCount) {
            val top = text.getLineTop(line)
            val height = text.getLineBottom(line) - top
            val inset = height * LINE_INSET_FRACTION
            val left = text.getLineLeft(line)
            val barHeight = height - 2 * inset
            drawRoundRect(
                brush = brush,
                topLeft = Offset(left, top + inset),
                size = Size(text.getLineRight(line) - left, barHeight),
                cornerRadius = CornerRadius(barHeight / 2),
            )
        }
    }
}
