// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.theme_dark
import dev.vladleesi.braindanceapp.resources.theme_light
import dev.vladleesi.braindanceapp.resources.theme_system
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.icons.Monitor
import dev.vladleesi.braindanceapp.ui.style.icons.Moon
import dev.vladleesi.braindanceapp.ui.style.icons.Sun
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val OptionHeight = 48.dp
private val TrackPadding = 3.dp
private val OptionIconSize = 17.dp

private val ThemeMode.label: StringResource
    get() =
        when (this) {
            ThemeMode.Light -> Res.string.theme_light
            ThemeMode.System -> Res.string.theme_system
            ThemeMode.Dark -> Res.string.theme_dark
        }

private val ThemeMode.icon: ImageVector
    get() =
        when (this) {
            ThemeMode.Light -> Sun
            ThemeMode.System -> Monitor
            ThemeMode.Dark -> Moon
        }

/**
 * Light, System and Dark as one pill of three segments (Settings on phones): an icon and the name in each, the chosen
 * one in the inverse colors. Choosing applies at once. It is a radio group, so a screen reader names the chosen one.
 */
@Composable
fun ThemeSegments(
    selectedMode: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(control, CornerShapes.pill)
                .padding(TrackPadding)
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.micro / 2),
    ) {
        ThemeMode.entries.forEach { mode ->
            val selected = mode == selectedMode
            val interactionSource = remember { MutableInteractionSource() }
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(OptionHeight)
                        .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                        .background(if (selected) inverse else control, CornerShapes.pill)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .selectable(
                            selected = selected,
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            role = Role.RadioButton,
                            onClick = { onSelect(mode) },
                        ),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space2, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = mode.icon,
                    contentDescription = null,
                    tint = if (selected) inverseText else textMuted,
                    modifier = Modifier.size(OptionIconSize),
                )
                Text(
                    text = stringResource(mode.label),
                    style =
                        productType.label.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                    color = if (selected) inverseText else text,
                )
            }
        }
    }
}

@Preview
@Composable
internal fun ThemeSegmentsPreview() {
    BraindanceTheme {
        ThemeSegments(selectedMode = ThemeMode.Dark, onSelect = {}, modifier = Modifier.padding(Dimens.space4))
    }
}
