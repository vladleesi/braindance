// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.focus
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.clickable as foundationClickable

// Foundation's clickable resolves LocalIndication itself, so no composed modifier is needed. A mouse pointer shows
// the hand cursor, as over a link; touch input is unaffected.
fun Modifier.clickable(
    rippleEnabled: Boolean = true,
    onClick: () -> Unit,
): Modifier =
    if (rippleEnabled) {
        pointerHoverIcon(PointerIcon.Hand)
            .foundationClickable(onClick = onClick)
    } else {
        pointerHoverIcon(PointerIcon.Hand)
            .foundationClickable(interactionSource = null, indication = null, onClick = onClick)
    }

/**
 * Whether this source has focus that the keyboard moved there, like CSS `:focus-visible`. A click or tap also focuses
 * a component, but Compose switches to touch input mode on every pointer press, so the result is false after pointer
 * use and true again once the keyboard moves focus.
 */
@Composable
fun InteractionSource.isFocusVisible(): Boolean {
    val focused by collectIsFocusedAsState()
    return focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
}

/**
 * Reports whether each pointer event, including wheel scrolls, comes from a mouse or trackpad. It observes events
 * before its children without consuming them.
 */
fun Modifier.observePointerType(onPointerType: (isMouse: Boolean) -> Unit): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                onPointerType(event.changes.any { change -> change.type == PointerType.Mouse })
            }
        }
    }

/**
 * Pads the bottom by the part of the software keyboard that covers this layout, so it ends at the keyboard's top
 * edge. `imePadding()` counts the keyboard from the bottom of the window, so under the bottom navigation bar, which the
 * keyboard covers as well, it also counted the bar and left a gap of the bar's height above the keyboard.
 *
 * Apply it to a viewport, before a scroll modifier: inside scrolled content, the layout's position moves with the
 * scroll.
 */
@Composable
fun Modifier.keyboardPadding(): Modifier = coveredBottomPadding(WindowInsets.ime)

/** Bottom padding for the part of [insets] that overlaps this layout, with [insets] measured from the root's bottom. */
internal fun Modifier.coveredBottomPadding(insets: WindowInsets): Modifier =
    this then CoveredBottomPaddingElement(insets)

private data class CoveredBottomPaddingElement(
    val insets: WindowInsets,
) : ModifierNodeElement<CoveredBottomPaddingNode>() {
    override fun create() = CoveredBottomPaddingNode(insets)

    override fun update(node: CoveredBottomPaddingNode) {
        node.update(insets)
    }
}

private class CoveredBottomPaddingNode(
    private var insets: WindowInsets,
) : Modifier.Node(),
    LayoutModifierNode,
    LayoutAwareModifierNode {
    // From the last placement. It changes only when the layout moves, not while the keyboard animates; a change
    // measures again.
    private var distanceToRootBottom by mutableIntStateOf(0)

    fun update(insets: WindowInsets) {
        if (insets != this.insets) {
            this.insets = insets
            invalidateMeasurement()
        }
    }

    // Reading the insets while measuring keeps the keyboard animation to layout passes, without recomposition.
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val covered = (insets.getBottom(this) - distanceToRootBottom).coerceAtLeast(0)
        val placeable = measurable.measure(constraints.offset(vertical = -covered))
        return layout(placeable.width, constraints.constrainHeight(placeable.height + covered)) {
            placeable.place(0, 0)
        }
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        val root = coordinates.findRootCoordinates()
        val bottom = root.localBoundingBoxOf(coordinates, clipBounds = false).bottom
        distanceToRootBottom = (root.size.height - bottom).roundToInt().coerceAtLeast(0)
    }
}

/**
 * Draws the keyboard-focus outline outside the element when [visible] (see [isFocusVisible]), cyan unless
 * [LocalFocusRingColor] says otherwise.
 */
fun Modifier.focusRing(
    visible: Boolean,
    shape: Shape,
    width: Dp = Dimens.focusStroke,
): Modifier = if (visible) this then FocusRingElement(shape, width) else this

/**
 * The colour of [focusRing]. Cyan reads on the dark surfaces. A page whose surface is light gives the dark ink instead,
 * which is 3 to 1 or better there.
 */
internal val LocalFocusRingColor = compositionLocalOf { focus }

private data class FocusRingElement(
    val shape: Shape,
    val width: Dp,
) : ModifierNodeElement<FocusRingNode>() {
    override fun create() = FocusRingNode(shape, width)

    override fun update(node: FocusRingNode) {
        node.shape = shape
        node.width = width
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "focusRing"
        properties["shape"] = shape
        properties["width"] = width
    }
}

private class FocusRingNode(
    var shape: Shape,
    var width: Dp,
) : Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {
    override fun ContentDrawScope.draw() {
        drawContent()
        val color = currentValueOf(LocalFocusRingColor)
        val stroke = width.toPx()
        val inset = Dimens.focusOffset.toPx() + stroke / 2
        val outline = shape.createOutline(Size(size.width + inset * 2, size.height + inset * 2), layoutDirection, this)
        translate(left = -inset, top = -inset) {
            drawOutline(outline, color, style = Stroke(stroke))
        }
    }
}

/**
 * Eases this element's height when its content grows or shrinks, as when a list opens, so what is below it glides
 * instead of jumping. Unlike `animateContentSize` it never clips: a selected chip's trail, a button's ripple, and a
 * hover lift can reach past the bounds while it runs. With reduced motion the change is immediate.
 */
@Composable
fun Modifier.smoothResize(): Modifier = if (prefersReducedMotion()) this else this.then(SmoothResizeElement)

private object SmoothResizeElement : ModifierNodeElement<SmoothResizeNode>() {
    override fun create() = SmoothResizeNode()

    override fun update(node: SmoothResizeNode) = Unit

    override fun hashCode() = SMOOTH_RESIZE_HASH

    override fun equals(other: Any?) = other === this

    override fun InspectorInfo.inspectableProperties() {
        name = "smoothResize"
    }
}

private const val SMOOTH_RESIZE_HASH = 31

private class SmoothResizeNode :
    Modifier.Node(),
    LayoutModifierNode {
    private var height: Animatable<Int, AnimationVector1D>? = null
    private var target = 0

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val animation = height
        val shown =
            if (animation == null) {
                height = Animatable(placeable.height, Int.VectorConverter)
                placeable.height
            } else {
                if (placeable.height != target) {
                    coroutineScope.launch { animation.animateTo(placeable.height, tween(Dimens.MOTION_MILLIS)) }
                }
                animation.value
            }
        target = placeable.height
        return layout(placeable.width, shown) { placeable.place(0, 0) }
    }
}

/**
 * Gives one line of text [size] tall letters a box of [lineHeight] times that size, with the letters in its middle, as
 * CSS does. A line height below the font's own height does not shrink a text of one line, so the text is measured
 * without the parent's height limit: in the space left for the line it would be pushed down and cut.
 */
internal fun Modifier.lineBox(
    size: TextUnit,
    lineHeight: Float,
): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val height = (size.toPx() * lineHeight).roundToInt()
        layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
    }

/**
 * Takes [top] and [bottom] back from a large heading's box. Compose leaves more room above the first line and below the
 * last of display-size text than a browser does for the same line height; the amounts are measured against the design
 * canvas.
 */
fun Modifier.trimHeading(
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val trimTop = top.roundToPx()
        val height = (placeable.height - trimTop - bottom.roundToPx()).coerceAtLeast(0)
        layout(placeable.width, height) { placeable.place(0, -trimTop) }
    }
