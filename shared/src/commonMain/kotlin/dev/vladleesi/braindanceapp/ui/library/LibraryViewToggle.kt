// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_view_grid
import dev.vladleesi.braindanceapp.resources.library_view_label
import dev.vladleesi.braindanceapp.resources.library_view_list
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.system.platformTouchTarget
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.icons.Grid
import dev.vladleesi.braindanceapp.ui.style.icons.ListLines
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import org.jetbrains.compose.resources.stringResource

private val ChoiceIconSize = 16.dp
private val CircleSize = 36.dp
private val CircleGap = 2.dp
private val TrackPadding = 3.dp
private val TrackWidth = CircleSize * 2 + CircleGap + TrackPadding * 2
private val TrackHeight = CircleSize + TrackPadding * 2

/**
 * The View choice of the Library, as the design draws it in both themes: an 80 by 42 pill in the control colour with
 * two 36 dp circles 2 apart, a grid and a list, the chosen one filled with the inverse colour. It is a group of two
 * radio buttons named "View", "Grid" and "List". Each choice is a square of the platform's touch target, 48 dp on
 * Android and 44 pt on iOS, side by side, so a press near the gap goes to the circle it is nearer to. The pill sits
 * centred on the two squares and each circle is moved toward the middle to its place in the pill.
 */
@Composable
internal fun LibraryViewToggle(
    mode: LibraryViewMode,
    onChoose: (LibraryViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(Res.string.library_view_label)
    val track = control
    Row(
        modifier =
            modifier
                .drawBehind {
                    val width = TrackWidth.toPx()
                    val height = TrackHeight.toPx()
                    drawRoundRect(
                        color = track,
                        topLeft = Offset((size.width - width) / 2, (size.height - height) / 2),
                        size = Size(width, height),
                        cornerRadius = CornerRadius(height / 2),
                    )
                }.selectableGroup()
                .semantics { contentDescription = label },
    ) {
        // From the centre of a touch square to its circle's centre in the pill.
        val inward = (platformTouchTarget - CircleSize - CircleGap) / 2
        ViewChoice(LibraryViewMode.Grid, Grid, stringResource(Res.string.library_view_grid), mode, onChoose, inward)
        ViewChoice(
            LibraryViewMode.List,
            ListLines,
            stringResource(Res.string.library_view_list),
            mode,
            onChoose,
            -inward,
        )
    }
}

@Composable
@Suppress("LongParameterList")
private fun ViewChoice(
    choice: LibraryViewMode,
    icon: ImageVector,
    name: String,
    mode: LibraryViewMode,
    onChoose: (LibraryViewMode) -> Unit,
    shift: Dp,
) {
    val chosen = choice == mode
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            Modifier
                .size(platformTouchTarget)
                .selectable(
                    selected = chosen,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.RadioButton,
                    onClick = { onChoose(choice) },
                ).pointerHoverIcon(PointerIcon.Hand)
                .clearAndSetSemantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .offset(x = shift)
                    .size(CircleSize)
                    .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                    .clip(CornerShapes.pill)
                    .background(if (chosen) inverse else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (chosen) inverseText else textMuted,
                modifier = Modifier.size(ChoiceIconSize),
            )
        }
    }
}

@Preview
@Composable
internal fun LibraryViewToggleDarkPreview() {
    BraindanceTheme {
        Box(Modifier.padding(Dimens.space4)) { LibraryViewToggle(LibraryViewMode.List, onChoose = {}) }
    }
}

@Preview
@Composable
internal fun LibraryViewToggleLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Box(Modifier.padding(Dimens.space4)) { LibraryViewToggle(LibraryViewMode.Grid, onChoose = {}) }
    }
}
