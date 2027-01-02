// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_close_editor
import dev.vladleesi.braindanceapp.resources.game_log_discard
import dev.vladleesi.braindanceapp.resources.game_log_discard_body
import dev.vladleesi.braindanceapp.resources.game_log_discard_title
import dev.vladleesi.braindanceapp.resources.game_log_keep_editing
import dev.vladleesi.braindanceapp.resources.game_log_remove_body
import dev.vladleesi.braindanceapp.resources.game_log_remove_confirm
import dev.vladleesi.braindanceapp.resources.game_log_remove_title
import dev.vladleesi.braindanceapp.resources.game_log_unsure_body
import dev.vladleesi.braindanceapp.resources.game_log_unsure_title
import dev.vladleesi.braindanceapp.ui.components.DangerButton
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What the editor asks before changes are lost: whether to discard them, to remove the game all the same, or to close
 * without knowing whether they were saved. Keeping them is where the focus starts.
 */
@Composable
internal fun GameLogQuestion(
    state: GameLogState.Open,
    actions: GameLogActions,
    modifier: Modifier = Modifier,
) {
    val asked = state.asked()
    val keep = remember { FocusRequester() }
    LaunchedEffect(Unit) { keep.requestFocus() }
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = Dimens.space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        Text(
            text = stringResource(asked.title),
            style = productType.h3,
            color = foreground,
            modifier =
                Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
        )
        Text(text = stringResource(asked.body), style = productType.body, color = textMuted)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = Dimens.space2),
            horizontalArrangement = Arrangement.spacedBy(Dimens.buttonGap, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(Dimens.buttonGap),
        ) {
            TonalButton(onClick = actions.onKeepEditing, modifier = Modifier.focusRequester(keep)) {
                Text(stringResource(Res.string.game_log_keep_editing), style = productType.label)
            }
            DangerButton(text = stringResource(asked.answer), onClick = actions.onDiscard)
        }
    }
}

private class Asked(
    val title: StringResource,
    val body: StringResource,
    val answer: StringResource,
)

private fun GameLogState.Open.asked(): Asked =
    when {
        removesOnDiscard ->
            Asked(
                Res.string.game_log_remove_title,
                Res.string.game_log_remove_body,
                Res.string.game_log_remove_confirm,
            )
        isSaveUnknown ->
            Asked(
                Res.string.game_log_unsure_title,
                Res.string.game_log_unsure_body,
                Res.string.game_log_close_editor,
            )
        else ->
            Asked(
                Res.string.game_log_discard_title,
                Res.string.game_log_discard_body,
                Res.string.game_log_discard,
            )
    }
