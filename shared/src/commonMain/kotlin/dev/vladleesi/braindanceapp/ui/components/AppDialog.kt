// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import Close
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.text

private val CloseIconSize = 20.dp

/**
 * A modal card over the page: a heading, with a close X when [closeDescription] names it, what [content] says, and
 * the [actions] stacked full width under it. Back asks to dismiss ([onDismissRequest]), and a tap outside does not, so
 * a stray touch never answers the question.
 *
 * The title comes first in reading order and names the card (`paneTitle`) for TalkBack. VoiceOver starts at the first
 * element of a new dialog layer, which is the title for the same reason. No button takes focus on its own: a person
 * who has not read the question is not given an answer. The whole card scrolls and keeps clear of the keyboard, so
 * larger text, a short window, and a field in [content] all stay reachable.
 */
@Composable
internal fun AppDialog(
    title: String,
    onDismissRequest: () -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    closeDescription: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalCoverEffect()
    if (LocalInspectionMode.current) {
        // A preview has no window to put a dialog in, so it draws the card in place.
        Box(modifier = modifier.padding(Dimens.space4), contentAlignment = Alignment.Center) {
            AppDialogSurface(title, onDismissRequest, actions, closeDescription, content)
        }
        return
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
            ),
    ) {
        Box(
            // Safe drawing includes the keyboard, so the card moves up for it instead of sitting under it.
            modifier = modifier.fillMaxSize().safeDrawingPadding().padding(Dimens.space4),
            contentAlignment = Alignment.Center,
        ) {
            AppDialogSurface(
                title,
                onDismissRequest,
                actions,
                closeDescription,
                content,
                Modifier.verticalScroll(rememberScrollState()),
            )
        }
    }
}

/**
 * The card of [AppDialog], which both the window and the in-place preview draw. A window passes its scroll in
 * [modifier], since its height is bounded. A preview measures the card without a bound and could not scroll.
 */
@Composable
private fun AppDialogSurface(
    title: String,
    onDismissRequest: () -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    closeDescription: String?,
    content: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            Modifier
                .widthIn(max = Dimens.authFormWidth)
                .fillMaxWidth()
                .background(surface, CornerShapes.large)
                .then(modifier)
                .padding(horizontal = Dimens.space5, vertical = Dimens.space6)
                .semantics { paneTitle = title },
        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = productType.h3,
                color = text,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            // A close X in the header, for a form: the same as the Cancel button, as a corner has it.
            if (closeDescription != null) {
                IconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier.size(Dimens.touchMin).pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(
                        imageVector = Close,
                        contentDescription = closeDescription,
                        tint = text,
                        modifier = Modifier.size(CloseIconSize),
                    )
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.space3),
            content = content,
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.buttonGap),
            content = actions,
        )
    }
}

@Preview
@Composable
internal fun AppDialogPreview() {
    BraindanceTheme {
        AppDialog(
            title = "Saving your library",
            onDismissRequest = {},
            actions = { TonalButton(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("Cancel") } },
        ) {
            Text("Sending 3 changes from this device before you sign out.", style = productType.body)
        }
    }
}

@Preview
@Composable
internal fun AppDialogLightPreview() {
    BraindanceTheme(darkTheme = false) {
        AppDialog(
            title = "Saving your library",
            onDismissRequest = {},
            actions = { TonalButton(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("Cancel") } },
        ) {
            Text("Sending 3 changes from this device before you sign out.", style = productType.body)
        }
    }
}
