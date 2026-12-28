// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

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
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Icon
import androidx.compose.material.LocalContentColor
import androidx.compose.material.LocalMinimumInteractiveComponentEnforcement
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.DarkAppColors
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.disabledFill
import dev.vladleesi.braindanceapp.ui.style.disabledText
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroControl
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.icons.ArrowUpRight
import dev.vladleesi.braindanceapp.ui.style.icons.Globe
import dev.vladleesi.braindanceapp.ui.style.icons.XLogo
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.onDanger
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.tonal
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible

// Comfortable for touch, and the same height for every text button so rows of them align.
internal val ButtonMinHeight = Dimens.controlLg
private val ButtonContentPadding = PaddingValues(horizontal = Dimens.space6, vertical = Dimens.space3)

// A secondary button pads 20 dp at the sides; the primary one 24 dp.
private val SecondaryContentPadding = PaddingValues(horizontal = Dimens.space5, vertical = Dimens.space3)

/** A button's label: 16 dp, SemiBold on the primary button and Medium on the others. */
@Composable
internal fun buttonTextStyle(weight: FontWeight): TextStyle =
    productType.label.copy(
        fontSize = ButtonText,
        fontWeight = weight,
    )

private val ButtonText = 16.sp
private val TrailingIconSize = 18.dp

/**
 * The size of a tonal button, as proportions that scale together: the minimum height, the side padding of a labeled
 * button, and the icon. [Regular] is the height of every other button and the wishlist toggle. [Compact] is a step
 * smaller, for dense groups of repeated links, where regular pills would crowd the card. A button grows past its
 * height when the system font scale needs it.
 *
 * Compact is below the 48 dp touch-target guideline, so keep at least [Dimens.space2] between compact buttons.
 */
enum class ButtonSize(
    internal val minHeight: Dp,
    internal val sidePadding: Dp,
    internal val iconSize: Dp,
) {
    Regular(minHeight = ButtonMinHeight, sidePadding = Dimens.space5, iconSize = 20.dp),
    Compact(minHeight = Dimens.touchMin, sidePadding = Dimens.space4, iconSize = 18.dp),
}

/** Selects the colors of the shared primary and tonal buttons. */
enum class ButtonPalette {
    /** Follow the app's current light or dark theme. */
    Theme,

    /** Use the Ink surface colors over dark artwork or another dark background in either app theme. */
    OnDarkBackground,
}

private val ProgressStrokeWidth = 2.dp

/**
 * The main action. The resting trail grows on pointer hover and disappears on press.
 * Loading keeps the button's colors and replaces the leading or trailing icon with progress.
 * Pass [ButtonPalette.OnDarkBackground] as [palette] when the background stays dark in both themes. A
 * [contentDescription] is what a screen reader reads in place of [text], for a label that says more than the text does.
 */
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    trailingIcon: ImageVector? = null,
    trailingIconDescription: String? = null,
    palette: ButtonPalette = ButtonPalette.Theme,
    leadingIcon: ImageVector? = null,
    contentDescription: String? = null,
    contentPadding: PaddingValues = ButtonContentPadding,
    minHeight: Dp = Dimens.controlXl,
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
    val onDarkBackground = palette == ButtonPalette.OnDarkBackground
    val fill = if (onDarkBackground) heroText else inverse
    val contentColor =
        when {
            enabled && onDarkBackground -> hero
            enabled -> inverseText
            onDarkBackground -> DarkAppColors.disabledText
            else -> disabledText
        }
    // [minHeight] is the height, so Material adds no room of its own around a pill lower than 48 dp.
    CompositionLocalProvider(LocalMinimumInteractiveComponentEnforcement provides false) {
        Button(
            onClick = onClick,
            modifier =
                modifier
                    .heightIn(min = minHeight)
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
                    disabledBackgroundColor =
                        when {
                            enabled -> fill
                            onDarkBackground -> DarkAppColors.disabledFill
                            else -> disabledFill
                        },
                    disabledContentColor = contentColor,
                ),
            contentPadding = contentPadding,
        ) {
            if (leadingIcon != null && !loading) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(TrailingIconSize))
                Spacer(Modifier.width(Dimens.space2))
            }
            Text(
                text = text,
                style = buttonTextStyle(FontWeight.SemiBold),
                color = contentColor,
                // The label replaces the text, so a screen reader reads one thing and not the label and then the text.
                modifier =
                    if (contentDescription == null) {
                        Modifier
                    } else {
                        Modifier.clearAndSetSemantics { this.contentDescription = contentDescription }
                    },
            )
            if (loading) {
                Spacer(Modifier.width(Dimens.space2))
                ButtonProgress(color = contentColor)
            } else if (trailingIcon != null) {
                Spacer(Modifier.width(Dimens.space2))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = trailingIconDescription,
                    tint = contentColor,
                    modifier = Modifier.size(TrailingIconSize),
                )
            }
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
 * button dims its content; content that sets its own color should follow [enabled] too. [palette] selects the
 * colors for the app theme or a dark backdrop.
 */
@Composable
fun TonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CornerShapes.pill,
    size: ButtonSize = ButtonSize.Regular,
    contentPadding: PaddingValues = SecondaryContentPadding,
    palette: ButtonPalette = ButtonPalette.Theme,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val onDarkBackground = palette == ButtonPalette.OnDarkBackground
    val fill = if (onDarkBackground) heroControl else tonal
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
                contentColor = if (onDarkBackground) heroText else foreground,
                disabledBackgroundColor = fill,
                disabledContentColor = disabledText,
            ),
        contentPadding = contentPadding,
        content = content,
    )
}

/**
 * The action that destroys something, such as deleting the account: a pill filled with the danger color. Use it once
 * per view, beside a [TonalButton] that keeps things as they are, and only after the person has confirmed they
 * understand. It has no trail, so it never reads as the main action. While [loading] it shows progress and ignores
 * presses.
 */
@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val interactive = enabled && !loading
    Button(
        onClick = { if (interactive) onClick() },
        modifier =
            modifier
                .heightIn(min = ButtonMinHeight)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                .pointerHoverIcon(if (interactive) PointerIcon.Hand else PointerIcon.Default),
        enabled = enabled,
        shape = CornerShapes.pill,
        interactionSource = interactionSource,
        elevation = null,
        colors =
            ButtonDefaults.buttonColors(
                backgroundColor = danger,
                contentColor = onDanger,
                disabledBackgroundColor = disabledFill,
                disabledContentColor = disabledText,
            ),
        contentPadding = SecondaryContentPadding,
    ) {
        if (loading) {
            ButtonProgress(color = onDanger)
        } else {
            Text(text = text, style = buttonTextStyle(FontWeight.SemiBold))
        }
    }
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
    palette: ButtonPalette = ButtonPalette.Theme,
) {
    TonalButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size = size,
        palette = palette,
        contentPadding = PaddingValues(horizontal = size.sidePadding, vertical = Dimens.space1),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LocalContentColor.current,
            modifier = Modifier.size(size.iconSize),
        )
        Spacer(Modifier.width(Dimens.space2))
        Text(
            text = text,
            style = buttonTextStyle(FontWeight.Medium),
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
    palette: ButtonPalette = ButtonPalette.Theme,
) {
    TonalButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        size = size,
        palette = palette,
        contentPadding = PaddingValues(Dimens.space1),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = LocalContentColor.current,
            modifier = Modifier.size(size.iconSize),
        )
    }
}

@Preview
@Composable
internal fun ButtonsPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(background).padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            PrimaryButton(text = "Explore games", onClick = {})
            PrimaryButton(text = "Get giveaway", onClick = {}, trailingIcon = ArrowUpRight)
            PrimaryButton(text = "Add to collection", onClick = {}, loading = true)
            PrimaryButton(text = "Add to collection", onClick = {}, enabled = false)
            TonalButton(onClick = {}) { Text(text = "Retry", style = buttonTextStyle(FontWeight.Medium)) }
            DangerButton(text = "Delete my account", onClick = {})
            DangerButton(text = "Delete my account", onClick = {}, enabled = false)
            ButtonSize.entries.forEach { size ->
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                    TonalLabelButton(text = "Official site", icon = Globe, onClick = {}, size = size)
                    TonalLabelButton(text = "Disabled", icon = Globe, onClick = {}, enabled = false, size = size)
                    TonalIconButton(icon = XLogo, contentDescription = "X", onClick = {}, size = size)
                }
            }
        }
    }
}
