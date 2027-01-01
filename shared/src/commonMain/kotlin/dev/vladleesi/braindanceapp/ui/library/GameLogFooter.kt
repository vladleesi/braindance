// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_cancel
import dev.vladleesi.braindanceapp.resources.game_log_close_editor
import dev.vladleesi.braindanceapp.resources.game_log_remove
import dev.vladleesi.braindanceapp.resources.game_log_save
import dev.vladleesi.braindanceapp.resources.game_log_saving
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import org.jetbrains.compose.resources.stringResource

/** What stopped a save, when no field says it, and the buttons under the fields. */
@Composable
internal fun GameLogFooter(
    state: GameLogState.Open,
    wide: Boolean,
    gutter: Dp,
    actions: GameLogActions,
) {
    val problem = state.problem?.takeUnless { it.isOfAField() }
    val saving = state.saving
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = gutter)
                .padding(top = Dimens.space3, bottom = if (wide) Dimens.space6 else Dimens.space4),
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        if (problem != null) LibraryProblemText(problem.text())
        if (state.isGameGone) {
            TonalButton(onClick = actions.onClose, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.game_log_close_editor), style = productType.label)
            }
        } else if (wide) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.buttonGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameLogRemove(actions.onRemove, enabled = !saving, modifier = Modifier.weight(1f))
                GameLogCancel(actions.onClose, enabled = !saving)
                GameLogSave(actions.onSave, saving)
            }
        } else {
            GameLogRemove(actions.onRemove, enabled = !saving)
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.buttonGap)) {
                GameLogCancel(actions.onClose, enabled = !saving, modifier = Modifier.weight(1f))
                GameLogSave(actions.onSave, saving, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** Whether the editor says it under a field rather than with the buttons. */
private fun LogProblem.isOfAField(): Boolean =
    this == LogProblem.Hours ||
        this == LogProblem.StartOutOfRange ||
        this == LogProblem.FinishOutOfRange ||
        this == LogProblem.FinishBeforeStart

@Composable
private fun GameLogRemove(
    onRemove: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        Text(
            text = stringResource(Res.string.game_log_remove),
            style = productType.label.copy(fontWeight = FontWeight.SemiBold),
            color = danger,
            modifier =
                Modifier
                    .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                    .clip(CornerShapes.pill)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onRemove,
                    ).heightIn(min = Dimens.touchMin)
                    .wrapContentHeight(),
        )
    }
}

@Composable
private fun GameLogCancel(
    onCancel: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    TonalButton(onClick = onCancel, modifier = modifier, enabled = enabled) {
        Text(stringResource(Res.string.game_log_cancel), style = productType.label)
    }
}

@Composable
private fun GameLogSave(
    onSave: () -> Unit,
    saving: Boolean,
    modifier: Modifier = Modifier,
) {
    PrimaryButton(
        text = stringResource(if (saving) Res.string.game_log_saving else Res.string.game_log_save),
        onClick = onSave,
        modifier = modifier,
        loading = saving,
        minHeight = Dimens.controlLg,
    )
}
