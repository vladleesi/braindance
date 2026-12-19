// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.library

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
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

private val ChoiceIconSize = 18.dp

/**
 * The View choice of the Library: a pill with a grid and a list button, the chosen one filled. It is a group of two
 * radio buttons named "View", "Grid" and "List". Each choice is a square of the platform's touch target, 48 dp on
 * Android and 44 pt on iOS, with a circle 8 smaller drawn in it.
 */
@Composable
internal fun LibraryViewToggle(
    mode: LibraryViewMode,
    onChoose: (LibraryViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(Res.string.library_view_label)
    Row(
        modifier =
            modifier
                .clip(CornerShapes.pill)
                .background(control)
                .selectableGroup()
                .semantics { contentDescription = label },
    ) {
        ViewChoice(LibraryViewMode.Grid, Grid, stringResource(Res.string.library_view_grid), mode, onChoose)
        ViewChoice(LibraryViewMode.List, ListLines, stringResource(Res.string.library_view_list), mode, onChoose)
    }
}

@Composable
private fun ViewChoice(
    choice: LibraryViewMode,
    icon: ImageVector,
    name: String,
    mode: LibraryViewMode,
    onChoose: (LibraryViewMode) -> Unit,
) {
    val chosen = choice == mode
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            Modifier
                .size(platformTouchTarget)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                .selectable(
                    selected = chosen,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.RadioButton,
                    onClick = { onChoose(choice) },
                ).pointerHoverIcon(PointerIcon.Hand)
                .clearAndSetSemantics { contentDescription = name }
                .padding(Dimens.space1),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.fillMaxSize().clip(CornerShapes.pill).background(if (chosen) inverse else control),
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
