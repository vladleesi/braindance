// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LogVerdict
import dev.vladleesi.braindanceapp.ui.style.Dimens

/** The narrowest a field gets, times the text size, before the two columns become one. */
private val CellMinWidth = 152.dp

/** The fields of an open log, scrolling in [body], with the buttons under them. */
@Composable
internal fun ColumnScope.GameLogForm(
    state: GameLogState.Open,
    actions: GameLogActions,
    wide: Boolean,
    gutter: Dp,
    modifier: Modifier = Modifier,
) {
    // Each press of Save, so that the field that stops it takes the focus every time.
    var attempt by remember { mutableIntStateOf(0) }
    val draft = state.draft
    val enabled = !state.isGameGone && !state.saving
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = gutter),
        verticalArrangement = Arrangement.spacedBy(if (wide) Dimens.space5 else Dimens.space4),
    ) {
        GameLogVerdicts(
            chosen = LogVerdict.fromApiName(draft.edited.rating),
            onChoose = actions.onVerdict,
            wide = wide,
            enabled = enabled,
        )
        GameLogGrid(gameLogCells(state, actions, wide, attempt), wide)
        GameLogAward(
            word = state.achievements,
            isOn = draft.edited.allAchievements,
            onChange = actions.onAllAchievements,
            enabled = enabled,
        )
        GameLogNotesField(text = draft.edited.notes, onChange = actions.onNotes, enabled = enabled)
        Spacer(Modifier.height(Dimens.micro))
    }
    GameLogFooter(
        state = state,
        wide = wide,
        gutter = gutter,
        actions =
            actions.copy(
                onSave = {
                    attempt++
                    actions.onSave()
                },
            ),
    )
}

@Composable
private fun GameLogGrid(
    cells: List<GameLogCell>,
    wide: Boolean,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = if (wide) Dimens.space4 else Dimens.space3
        val columns = if (maxWidth >= CellMinWidth * LocalDensity.current.fontScale * 2 + gap) 2 else 1
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            maxItemsInEachRow = columns,
        ) {
            cells.forEach { cell ->
                key(cell.id) { cell.content(Modifier.weight(1f)) }
            }
            // A last field on its own line stays as wide as the others.
            if (cells.size % columns != 0) Spacer(Modifier.weight(1f))
        }
    }
}
