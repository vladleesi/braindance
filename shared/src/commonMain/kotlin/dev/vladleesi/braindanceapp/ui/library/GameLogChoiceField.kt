// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import Check
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_done
import dev.vladleesi.braindanceapp.ui.components.AppBottomSheet
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.rememberAppSheetState
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.ChevronDown
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import org.jetbrains.compose.resources.stringResource

private val ValueIconSize = 16.dp
private val ChevronSize = 18.dp
private val MarkSize = 20.dp
private val MarkTick = 12.dp
private val OptionHeight = 48.dp

/**
 * A field that opens its choices: a menu under it on a wide screen, and a sheet over the editor on a phone. With
 * [multiple] each press toggles a choice and the list stays until it is closed.
 */
@Composable
internal fun GameLogChoiceField(
    label: String,
    value: String,
    options: List<GameLogOption>,
    wide: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    multiple: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        GameLogLabel(label, modifier = Modifier.clearAndSetSemantics {})
        Box {
            GameLogChoiceButton(
                label = label,
                value = value,
                icon = options.singleOrNull { it.isSelected }?.icon,
                enabled = enabled,
                onClick = { open = true },
            )
            if (wide) {
                DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }) {
                    options.forEach { option ->
                        GameLogOptionRow(option, multiple) {
                            option.onChoose()
                            if (!multiple) open = false
                        }
                    }
                }
            }
        }
    }
    if (!wide && open && enabled) {
        GameLogChoiceSheet(label, options, multiple, onClose = { open = false })
    }
}

@Composable
private fun GameLogChoiceButton(
    label: String,
    value: String,
    icon: ImageVector?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(CornerShapes.row)
                .logFieldSurface(focused = interactionSource.isFocusVisible(), hovered = hovered && enabled)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.DropdownList,
                    onClick = onClick,
                ).semantics(mergeDescendants = true) { contentDescription = "$label: $value" }
                .padding(horizontal = Dimens.space3, vertical = Dimens.space2)
                .alpha(if (enabled) 1f else DISABLED_ALPHA),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = foreground, modifier = Modifier.size(ValueIconSize))
        }
        Text(
            text = value,
            style = productType.label,
            color = foreground,
            modifier = Modifier.weight(1f).clearAndSetSemantics {},
        )
        Icon(ChevronDown, contentDescription = null, tint = textMuted, modifier = Modifier.size(ChevronSize))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameLogChoiceSheet(
    label: String,
    options: List<GameLogOption>,
    multiple: Boolean,
    onClose: () -> Unit,
) {
    AppBottomSheet(
        title = label,
        onDismissRequest = onClose,
        sheetState = rememberAppSheetState(),
        dragHandle = { DragHandle() },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.space2)
                    .padding(bottom = Dimens.space4),
        ) {
            Text(
                text = label,
                style = productType.h3,
                color = foreground,
                modifier = Modifier.padding(horizontal = Dimens.space3).semantics { heading() },
            )
            Spacer(Modifier.height(Dimens.space2))
            options.forEach { option ->
                GameLogOptionRow(option, multiple) {
                    option.onChoose()
                    if (!multiple) onClose()
                }
            }
            if (multiple) {
                TonalButton(
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.space2, vertical = Dimens.space2),
                ) {
                    Text(stringResource(Res.string.game_log_done))
                }
            }
        }
    }
}

@Composable
private fun GameLogOptionRow(
    option: GameLogOption,
    multiple: Boolean,
    onPress: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val press =
        if (multiple) {
            Modifier.toggleable(
                value = option.isSelected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Checkbox,
                onValueChange = { onPress() },
            )
        } else {
            Modifier.selectable(
                selected = option.isSelected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = onPress,
            )
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = OptionHeight)
                .clip(CornerShapes.row)
                .then(press)
                .padding(horizontal = Dimens.space3, vertical = Dimens.space2),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        option.icon?.let {
            Icon(it, contentDescription = null, tint = foreground, modifier = Modifier.size(ValueIconSize))
        }
        Text(
            text = option.label,
            style =
                productType.label.copy(
                    fontWeight = if (option.isSelected) FontWeight.SemiBold else FontWeight.Medium,
                ),
            color = foreground,
            modifier = Modifier.weight(1f),
        )
        GameLogMark(option.isSelected, if (multiple) CornerShapes.thumbnail else CornerShapes.pill)
    }
}

/** The round or square mark of a choice, filled with a tick when it is chosen. */
@Composable
private fun GameLogMark(
    isSelected: Boolean,
    shape: Shape,
) {
    Box(
        modifier =
            Modifier
                .size(MarkSize)
                .clip(shape)
                .then(
                    if (isSelected) {
                        Modifier.background(inverse)
                    } else {
                        Modifier.border(Dimens.one, textMuted, shape)
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(Check, contentDescription = null, tint = inverseText, modifier = Modifier.size(MarkTick))
        }
    }
}

private const val DISABLED_ALPHA = 0.6f
