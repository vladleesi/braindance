// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import ChevronLeft
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.placeholder

private const val CHEVRON_UP_ROTATION = 90f
private val InlineActionHorizontalPadding = Dimens.space2

internal enum class DisclosureLayout {
    Vertical,
    Inline,
}

/** The control for revealing content, with a chevron that turns up when expanded. */
@Composable
internal fun DisclosureButton(
    label: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    layout: DisclosureLayout = DisclosureLayout.Vertical,
    placeholder: Boolean = false,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) CHEVRON_UP_ROTATION else -CHEVRON_UP_ROTATION,
        animationSpec = if (prefersReducedMotion()) snap() else tween(Dimens.MOTION_MILLIS),
        label = "Disclosure chevron",
    )
    val inline = layout == DisclosureLayout.Inline
    InlineAction(
        label = AnnotatedString(label),
        onClick = onClick,
        modifier =
            modifier
                .then(if (inline) Modifier else Modifier.offset(x = -InlineActionHorizontalPadding))
                .placeholder(placeholder, CornerShapes.small),
        enabled = !placeholder,
    ) { active ->
        val nudge by animateDpAsState(
            targetValue = if (active) Dimens.micro else 0.dp,
            animationSpec = if (prefersReducedMotion()) snap() else tween(Dimens.MOTION_MILLIS),
            label = "Disclosure chevron nudge",
        )
        Icon(
            imageVector = ChevronLeft,
            contentDescription = null,
            tint = text,
            // Down while it offers more, up while it offers less.
            modifier = Modifier.offset(y = if (expanded) -nudge else nudge).size(Dimens.space4).rotate(rotation),
        )
    }
}

/**
 * Text actions with no ripple: the label is underlined while hovered or pressed, and keyboard focus shows a ring.
 * [trailing] receives whether the action is hovered or pressed.
 */
@Suppress("LongParameterList")
@Composable
internal fun InlineAction(
    label: AnnotatedString,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = productType.label.copy(fontWeight = FontWeight.SemiBold),
    color: Color = text,
    enabled: Boolean = true,
    trailing: @Composable RowScope.(active: Boolean) -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val active = hovered || pressed
    Row(
        modifier =
            modifier
                .heightIn(min = Dimens.touchMin)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ).pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
                .wrapContentHeight()
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.small)
                .padding(horizontal = InlineActionHorizontalPadding, vertical = Dimens.micro),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The color is in the style, since iOS draws an underline in the style's color and not in the text's.
        val colored = style.copy(color = color)
        Text(
            text = label,
            style = if (active) colored.copy(textDecoration = TextDecoration.Underline) else colored,
            modifier = Modifier.weight(1f, fill = false),
        )
        trailing(active)
    }
}

@Preview
@Composable
internal fun DisclosureButtonPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
            DisclosureButton("Read more", expanded = false, onClick = {})
            DisclosureButton("Show less", expanded = true, onClick = {})
            DisclosureButton("Show 3 more", expanded = false, onClick = {}, layout = DisclosureLayout.Inline)
            DisclosureButton("Show fewer", expanded = true, onClick = {}, layout = DisclosureLayout.Inline)
        }
    }
}

@Preview
@Composable
internal fun InlineActionPreview() {
    BraindanceTheme {
        InlineAction(
            label = AnnotatedString("Game data by IGDB"),
            style = productType.caption,
            color = text,
            onClick = {},
        )
    }
}
