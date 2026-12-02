// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.theme_dark
import dev.vladleesi.braindanceapp.resources.theme_light
import dev.vladleesi.braindanceapp.resources.theme_system
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.icons.SidebarMonitor
import dev.vladleesi.braindanceapp.ui.style.icons.SidebarMoon
import dev.vladleesi.braindanceapp.ui.style.icons.SidebarSun
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val SegmentSize = 34.dp
private val SegmentGap = 2.dp
private val SegmentPadding = 3.dp
private val SegmentIconSize = 16.dp
internal const val THEME_SELECTION_MILLIS = 200

internal val ThemeMode.label: StringResource
    get() =
        when (this) {
            ThemeMode.Light -> Res.string.theme_light
            ThemeMode.System -> Res.string.theme_system
            ThemeMode.Dark -> Res.string.theme_dark
        }

internal val ThemeMode.icon: ImageVector
    get() =
        when (this) {
            ThemeMode.Light -> SidebarSun
            ThemeMode.System -> SidebarMonitor
            ThemeMode.Dark -> SidebarMoon
        }

/**
 * The compact theme switch of the expanded sidebar: three equal icon buttons in a pill, a radio group. The selected one
 * is an [inverse] circle that glides to the new choice and the icons change color with it; there is no trail. The
 * change applies at once. For the Appearance setting use [ThemePicker].
 */
@Composable
internal fun ThemeSelector(
    selectedMode: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = prefersReducedMotion()
    val thumbOffset by animateDpAsState(
        targetValue = (SegmentSize + SegmentGap) * selectedMode.ordinal,
        animationSpec = if (reduceMotion) snap() else tween(THEME_SELECTION_MILLIS),
        label = "Theme selection",
    )
    Box(
        modifier =
            modifier
                .background(control, CornerShapes.pill)
                .padding(SegmentPadding),
    ) {
        Box(
            Modifier
                .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                .size(SegmentSize)
                .background(inverse, CircleShape),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SegmentGap), modifier = Modifier.selectableGroup()) {
            ThemeMode.entries.forEach { mode ->
                ThemeSegment(mode = mode, selected = mode == selectedMode, onSelect = { onSelect(mode) })
            }
        }
    }
}

@Composable
private fun ThemeSegment(
    mode: ThemeMode,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val iconColor by animateColorAsState(
        targetValue = if (selected) inverseText else textMuted,
        animationSpec = if (prefersReducedMotion()) snap() else tween(THEME_SELECTION_MILLIS),
        label = "Theme segment color",
    )
    Box(
        modifier =
            Modifier
                .size(SegmentSize)
                .clip(CircleShape)
                .focusRing(interactionSource.isFocusVisible(), CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.RadioButton,
                    onClick = onSelect,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = mode.icon,
            contentDescription = stringResource(mode.label),
            tint = iconColor,
            modifier = Modifier.size(SegmentIconSize),
        )
    }
}

@Preview
@Composable
internal fun ThemeSelectorPreview() {
    BraindanceTheme {
        ThemeSelector(ThemeMode.System, {}, Modifier.padding(Dimens.space4))
    }
}
