// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import ChevronLeft
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.LocalContentColor
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.disabledFill
import dev.vladleesi.braindanceapp.ui.style.disabledText
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.icons.Globe
import dev.vladleesi.braindanceapp.ui.style.icons.OpenInNew
import dev.vladleesi.braindanceapp.ui.style.icons.XLogo
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.tonal
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible

// Comfortable for touch, and the same height for every text button so rows of them align.
internal val ButtonMinHeight = Dimens.controlLg
private val ButtonContentPadding = PaddingValues(horizontal = Dimens.space6, vertical = Dimens.compact)
private val TrailingIconSize = 18.dp

/**
 * The size of a tonal button, as proportions that scale together: the minimum height, the side padding of a labeled
 * button, and the icon. [Regular] is the height of every other button and the wishlist toggle. [Compact] is a step
 * smaller, for dense groups of repeated links, where regular pills would crowd the card. A button grows past its
 * height when the system font scale needs it.
 *
 * Compact is below the 48 dp touch-target guideline, so keep at least [Dimens.small] between compact buttons.
 */
enum class ButtonSize(
    internal val minHeight: Dp,
    internal val sidePadding: Dp,
    internal val iconSize: Dp,
) {
    Regular(minHeight = ButtonMinHeight, sidePadding = Dimens.space5, iconSize = 20.dp),
    Compact(minHeight = Dimens.touchMin, sidePadding = Dimens.space4, iconSize = 18.dp),
}

private val ProgressStrokeWidth = 2.dp

private const val OUTLINE_ALPHA = 0.4f
private val OutlineArrowSize = 16.dp

// The chevron icon points left; turned around, it is the forward arrow.
private const val OUTLINE_ARROW_ROTATION = 180f

/**
 * The main action. The resting trail grows on pointer hover and disappears on press.
 * Loading keeps the button's colors and replaces the leading or trailing icon with progress.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    trailingIcon: ImageVector? = null,
    trailingIconDescription: String? = null,
    onHero: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val interactive = enabled && !loading
    val shift =
        when {
            pressed -> Dimens.primaryPressShift
            hovered && interactive -> -Dimens.primaryHoverLift
            else -> 0.dp
        }
    val fill = if (onHero) heroText else inverse
    val contentColor =
        if (!enabled) {
            disabledText
        } else if (onHero) {
            hero
        } else {
            inverseText
        }
    Button(
        onClick = onClick,
        modifier =
            modifier
                .heightIn(min = if (desktopLayout() == null) Dimens.controlXl else ButtonMinHeight)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                .echoMovement(shift)
                .echoTrail(
                    step = if (hovered && interactive) Dimens.trailMd else Dimens.trailSm,
                    radius = Dimens.radiusPill,
                    visible = enabled && !pressed,
                ).pointerHoverIcon(if (interactive) PointerIcon.Hand else PointerIcon.Default),
        enabled = interactive,
        interactionSource = interactionSource,
        elevation = null,
        colors =
            ButtonDefaults.buttonColors(
                backgroundColor = fill,
                contentColor = contentColor,
                disabledBackgroundColor = if (enabled) fill else disabledFill,
                disabledContentColor = contentColor,
            ),
        contentPadding = ButtonContentPadding,
    ) {
        if (leadingIcon != null && !loading) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(TrailingIconSize))
            Spacer(Modifier.width(Dimens.space2))
        }
        Text(text = text, style = MaterialTheme.typography.button, color = contentColor)
        if (loading) {
            Spacer(Modifier.width(Dimens.small))
            ButtonProgress(color = contentColor)
        } else if (trailingIcon != null) {
            Spacer(Modifier.width(Dimens.small))
            Icon(
                imageVector = trailingIcon,
                contentDescription = trailingIconDescription,
                tint = contentColor,
                modifier = Modifier.size(TrailingIconSize),
            )
        }
    }
}

/** A small indeterminate progress indicator sized like a button's trailing icon, for an action that is underway. */
@Composable
fun ButtonProgress(
    color: Color,
    modifier: Modifier = Modifier,
) {
    CircularProgressIndicator(
        color = color,
        strokeWidth = ProgressStrokeWidth,
        modifier = modifier.size(TrailingIconSize),
    )
}

/**
 * A secondary action: a quiet pill on the raised neutral, for actions that sit beside content or repeat in a list,
 * such as store links and Retry. [content] is the button's row, usually a label and sometimes an icon. A disabled
 * button dims its content; content that sets its own color should follow [enabled] too.
 */
@Composable
fun TonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CornerShapes.pill,
    size: ButtonSize = ButtonSize.Regular,
    contentPadding: PaddingValues = ButtonContentPadding,
    onHero: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val fill = if (onHero) heroControl else tonal
    Button(
        onClick = onClick,
        modifier =
            modifier
                .heightIn(min = size.minHeight)
                .focusRing(interactionSource.isFocusVisible(), shape)
                .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default),
        enabled = enabled,
        shape = shape,
        interactionSource = interactionSource,
        elevation = null,
        colors =
            ButtonDefaults.buttonColors(
                backgroundColor = fill,
                contentColor = if (onHero) heroText else foreground,
                disabledBackgroundColor = fill,
                disabledContentColor = disabledText,
            ),
        contentPadding = contentPadding,
        content = content,
    )
}

/**
 * A [TonalButton] with an icon and a [text] label, centered together as one group, in the proportions of the
 * wishlist toggle. The button keeps its natural width unless [modifier] sets one, and the label ellipsizes when the
 * button is too narrow for it. A disabled button dims both.
 */
@Composable
fun TonalLabelButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: ButtonSize = ButtonSize.Regular,
) {
    TonalButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size = size,
        contentPadding = PaddingValues(horizontal = size.sidePadding, vertical = Dimens.tiny),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LocalContentColor.current,
            modifier = Modifier.size(size.iconSize),
        )
        Spacer(Modifier.width(Dimens.small))
        Text(
            text = text,
            style = MaterialTheme.typography.button,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/**
 * A [TonalButton] that shows only an [icon], for repeated actions that are known by their logo, such as a game's
 * social pages. [contentDescription] names it for screen readers and is required. Give it a size through
 * [modifier]; it is as tall as [size] says. Its [shape] is the small tile corner, or [CornerShapes.pill].
 */
@Composable
fun TonalIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CornerShapes.small,
    size: ButtonSize = ButtonSize.Regular,
) {
    TonalButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        size = size,
        contentPadding = PaddingValues(Dimens.tiny),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = LocalContentColor.current,
            modifier = Modifier.size(size.iconSize),
        )
    }
}

/**
 * A link to another part of the app: an outlined pill with a trailing arrow, so it reads as navigation and neither as
 * the main action nor as a [Tag]. It is compact, for use inside cards.
 */
@Composable
fun OutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        shape = CornerShapes.pill,
        border = BorderStroke(Dimens.one, foreground.copy(alpha = OUTLINE_ALPHA)),
        colors = ButtonDefaults.outlinedButtonColors(backgroundColor = Color.Transparent, contentColor = foreground),
        contentPadding = PaddingValues(horizontal = Dimens.compact, vertical = Dimens.small),
        modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
    ) {
        Text(text = text, color = foreground)
        Spacer(Modifier.width(Dimens.small))
        Icon(
            imageVector = ChevronLeft,
            contentDescription = null,
            modifier = Modifier.size(OutlineArrowSize).rotate(OUTLINE_ARROW_ROTATION),
        )
    }
}

@Preview
@Composable
internal fun ButtonsPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(background).padding(Dimens.medium),
            verticalArrangement = Arrangement.spacedBy(Dimens.medium),
        ) {
            PrimaryButton(text = "Explore games", onClick = {})
            PrimaryButton(text = "Get giveaway", onClick = {}, trailingIcon = OpenInNew)
            PrimaryButton(text = "Add to collection", onClick = {}, loading = true)
            PrimaryButton(text = "Add to collection", onClick = {}, enabled = false)
            TonalButton(onClick = {}) { Text(text = "Retry", style = MaterialTheme.typography.button) }
            ButtonSize.entries.forEach { size ->
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.small)) {
                    TonalLabelButton(text = "Official site", icon = Globe, onClick = {}, size = size)
                    TonalLabelButton(text = "Disabled", icon = Globe, onClick = {}, enabled = false, size = size)
                    TonalIconButton(icon = XLogo, contentDescription = "X", onClick = {}, size = size)
                }
            }
            OutlineButton(text = "Open Releases", onClick = {})
        }
    }
}
