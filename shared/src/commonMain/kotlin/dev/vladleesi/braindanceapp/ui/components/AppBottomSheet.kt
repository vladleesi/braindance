// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.animation.core.snap
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import dev.vladleesi.braindanceapp.system.prefersReducedMotion
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.surface
import androidx.compose.material3.MaterialTheme as Material3Theme

/**
 * A sheet that opens all the way and closes, with no half-open stop, as the app's sheets do. A swipe or a tap on the
 * scrim leaves it open while [mayHide] says no.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberAppSheetState(mayHide: () -> Boolean = { true }): SheetState {
    val currentMayHide by rememberUpdatedState(mayHide)
    val confirm = remember { { value: SheetValue -> value != SheetValue.Hidden || currentMayHide() } }
    return rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = confirm,
    )
}

/**
 * The app's modal bottom sheet: the surface colour and the top corners, the [dragHandle] the sheet's design draws,
 * [title] as the pane's name for screen readers, and the cover that holds other layers back while it is shown. It
 * keeps the app's indication and selection colours inside, and does not slide for a person who asked for less motion.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppBottomSheet(
    title: String,
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    dragHandle: @Composable () -> Unit,
    gesturesEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalCoverEffect()
    val indication = LocalIndication.current
    val selection = LocalTextSelectionColors.current
    val sheet: @Composable () -> Unit = {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            sheetGesturesEnabled = gesturesEnabled,
            // M3 names the sheet "Bottom Sheet" on its own surface, so the pane title goes on the same node.
            modifier = Modifier.semantics { paneTitle = title },
            shape = CornerShapes.sheetTop,
            containerColor = surface,
            contentColor = foreground,
            dragHandle = dragHandle,
        ) {
            // M3's theme replaces the app's indication and selection colours, so they come back inside.
            CompositionLocalProvider(LocalIndication provides indication, LocalTextSelectionColors provides selection) {
                content()
            }
        }
    }
    if (prefersReducedMotion()) {
        Material3Theme(motionScheme = SnapMotionScheme, content = sheet)
    } else {
        sheet()
    }
}

/** A motion scheme whose every spec jumps to the end, so the sheet does not slide for a person who asked for less. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private object SnapMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec() = snap<T>()

    override fun <T> fastSpatialSpec() = snap<T>()

    override fun <T> slowSpatialSpec() = snap<T>()

    override fun <T> defaultEffectsSpec() = snap<T>()

    override fun <T> fastEffectsSpec() = snap<T>()

    override fun <T> slowEffectsSpec() = snap<T>()
}
