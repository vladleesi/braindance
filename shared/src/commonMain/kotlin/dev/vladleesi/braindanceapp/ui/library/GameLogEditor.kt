// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_caption
import dev.vladleesi.braindanceapp.system.isLargeWindow
import dev.vladleesi.braindanceapp.ui.components.AppBottomSheet
import dev.vladleesi.braindanceapp.ui.components.ModalCoverEffect
import dev.vladleesi.braindanceapp.ui.components.rememberAppSheetState
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.surface
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The editor of one game's log, over the page: a sheet from the bottom on a phone and a dialog on a wide screen. It
 * shows while the log is open, returns the focus to the line it was opened from, or to [fallbackFocus] when the line
 * has gone, as after a removal, and asks the app to say "Saved" once for each save.
 */
@Composable
internal fun GameLogEditorHost(
    controller: GameLogController,
    fallbackFocus: FocusRequester,
) {
    val state by controller.model.state.collectAsStateWithLifecycle()
    val saved = LocalLogSavedNotice.current
    val savedCount = (state as? GameLogState.Closed)?.savedCount
    var announced by rememberSaveable { mutableIntStateOf(savedCount ?: 0) }
    LaunchedEffect(savedCount) {
        if (savedCount != null) {
            if (savedCount > announced) saved?.post()
            announced = savedCount
        }
    }
    val isOpen = state !is GameLogState.Closed
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(isOpen) {
        if (!isOpen && wasOpen) {
            if (controller.model.line.value != null) {
                controller.lineFocus.requestFocus()
            } else {
                fallbackFocus.requestFocus()
            }
        }
        wasOpen = isOpen
    }
    if (isOpen) {
        val actions = remember(controller) { controller.model.actions() }
        GameLogFocusRing {
            if (isLargeWindow()) GameLogDialog(state, actions) else GameLogSheet(state, actions)
        }
    }
}

/**
 * The sheet around [GameLogPanel]. A tap on the scrim and Back ask before they drop changes, as on the dialog. With
 * something to lose the sheet takes no swipe: a drag leaves a sheet that may not hide half dismissed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GameLogSheet(
    state: GameLogState,
    actions: GameLogActions,
) {
    val current by rememberUpdatedState(state)
    val scope = rememberCoroutineScope()
    val sheetState =
        rememberAppSheetState(
            mayHide = {
                val kept = current.holdsWork()
                // Material calls nothing else for the scrim and Back when the sheet may not hide, so they ask here.
                if (kept) actions.onClose()
                !kept
            },
        )
    AppBottomSheet(
        title = state.title(),
        onDismissRequest = {
            // With something to lose the sheet stays, or comes back should it have left.
            if (current.holdsWork()) scope.launch { sheetState.show() } else actions.onClose()
        },
        sheetState = sheetState,
        dragHandle = { DragHandle() },
        gesturesEnabled = !state.holdsWork(),
    ) {
        GameLogPanel(state, actions, wide = false, modifier = Modifier.imePadding())
    }
}

/** The card around [GameLogPanel] on a wide screen. A tap outside it asks as Cancel does. */
@Composable
private fun GameLogDialog(
    state: GameLogState,
    actions: GameLogActions,
) {
    ModalCoverEffect()
    val title = state.title()
    Dialog(
        onDismissRequest = actions.onClose,
        properties = DialogProperties(dismissOnBackPress = true, usePlatformDefaultWidth = false),
    ) {
        Box(
            // Safe drawing includes the keyboard, so the card moves up for it instead of sitting under it.
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(actions) { detectTapGestures { actions.onClose() } }
                    .safeDrawingPadding()
                    .padding(Dimens.space4),
            contentAlignment = Alignment.Center,
        ) {
            GameLogPanel(
                state = state,
                actions = actions,
                wide = true,
                modifier =
                    Modifier
                        .widthIn(max = DialogWidth)
                        .fillMaxWidth()
                        .background(surface, CornerShapes.large)
                        // A tap on the card stays on the card.
                        .pointerInput(Unit) { detectTapGestures {} }
                        .semantics { paneTitle = title },
            )
        }
    }
}

private val DialogWidth = 560.dp

/** Whether closing now would lose something, which the editor asks about. A save on its way cannot be closed. */
private fun GameLogState.holdsWork(): Boolean =
    this is GameLogState.Open && (saving || confirmingDiscard || draft.isChanged || draft.unconfirmed != null)

/** What a screen reader calls the sheet or the dialog. */
@Composable
private fun GameLogState.title(): String {
    val caption = stringResource(Res.string.game_log_caption)
    val name = game()?.name
    return if (name == null) caption else "$caption, $name"
}

internal fun GameLogState.game(): LogGame? =
    when (this) {
        is GameLogState.Closed -> null
        is GameLogState.Opening -> game
        is GameLogState.Failed -> game
        is GameLogState.Open -> game
    }
