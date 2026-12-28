// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import Check
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.style.tonal
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.placeholder

// Desktop chips pad 18 dp at the sides; phones 16 dp.
private val CountSize = 15.sp
private val SelectionIconSize = 16.dp

/** A selectable control, or a static outlined label when there is no action. */
@Composable
fun Chip(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    selected: Boolean? = null,
    role: Role = if (selected != null) Role.Tab else Role.Button,
    accessibleText: String? = null,
    placeholder: Boolean = false,
    count: Int? = null,
    minHeight: Dp = Dimens.touchMin,
    trailingIcon: ImageVector? = null,
) {
    val isSelected = selected == true
    if (onClick == null && !isSelected && !placeholder) {
        Tag(text = text, modifier = modifier)
        return
    }
    val interactionSource = remember { MutableInteractionSource() }
    val interaction =
        when {
            placeholder -> Modifier
            onClick == null ->
                Modifier.semantics(mergeDescendants = true) {
                    this.role = role
                    this.selected = true
                }
            selected != null ->
                Modifier.selectable(
                    selected = isSelected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = role,
                    onClick = onClick,
                )
            else ->
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = role,
                    onClick = onClick,
                )
        }
    val pressable = onClick != null && !placeholder && !isSelected
    val contentColor = if (isSelected) inverseText else foreground
    Row(
        modifier =
            modifier
                .placeholder(visible = placeholder, shape = CornerShapes.pill)
                .heightIn(min = minHeight)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                .clip(CornerShapes.pill)
                .background(if (isSelected) inverse else tonal)
                .then(interaction)
                .pointerHoverIcon(if (pressable) PointerIcon.Hand else PointerIcon.Default)
                .then(
                    if (accessibleText == null) {
                        Modifier
                    } else {
                        Modifier.semantics { contentDescription = accessibleText }
                    },
                ).padding(horizontal = Dimens.space4),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelected) {
            Icon(Check, contentDescription = null, tint = contentColor, modifier = Modifier.size(SelectionIconSize))
        }
        Text(
            text = text,
            style = productType.label.copy(fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) {
            Text(
                text = count.toString(),
                style = productType.numeral(CountSize),
                color = if (isSelected) contentColor else textMuted,
            )
        }
        trailingIcon?.let { icon ->
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(SelectionIconSize))
        }
    }
}

@Preview
@Composable
internal fun ChipPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(background).padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space2),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                Chip(text = "Adventure")
                Chip(text = "Base game", selected = true)
                Chip(text = "Deluxe Edition", selected = false, onClick = {})
                Chip(text = "+2 more", onClick = {})
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                Chip(text = "Adventure", placeholder = true)
                Chip(text = "Shooter", placeholder = true)
            }
        }
    }
}
