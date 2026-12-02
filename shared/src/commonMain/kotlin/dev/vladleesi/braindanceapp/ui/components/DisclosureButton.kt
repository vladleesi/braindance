// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import ChevronLeft
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.FocusVisibleIndication
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.placeholder

private const val CHEVRON_UP_ROTATION = 90f
private val InlineActionHorizontalPadding = Dimens.space2

// The ripple is centered because the touch target extends beyond the visible shape.
private val InlineActionIndication = FocusVisibleIndication(ripple(bounded = false))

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
    ) {
        Icon(
            imageVector = ChevronLeft,
            contentDescription = null,
            tint = text,
            modifier = Modifier.size(Dimens.space4).rotate(rotation),
        )
    }
}

/** Text actions with a clipped ripple and visible keyboard focus. */
@Suppress("LongParameterList")
@Composable
internal fun InlineAction(
    label: AnnotatedString,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = productType.label.copy(fontWeight = FontWeight.SemiBold),
    color: Color = text,
    enabled: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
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
                .clip(CornerShapes.small)
                .indication(interactionSource, InlineActionIndication)
                .padding(horizontal = InlineActionHorizontalPadding, vertical = Dimens.micro),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = style,
            color = color,
            modifier = Modifier.weight(1f, fill = false),
        )
        trailing()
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
