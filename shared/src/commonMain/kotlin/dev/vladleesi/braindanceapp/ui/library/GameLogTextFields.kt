// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_hours
import dev.vladleesi.braindanceapp.resources.game_log_hours_unit
import dev.vladleesi.braindanceapp.resources.game_log_main_story
import dev.vladleesi.braindanceapp.resources.game_log_notes
import dev.vladleesi.braindanceapp.resources.game_log_notes_private
import dev.vladleesi.braindanceapp.resources.library_field_counter
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.accent
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.stringResource

private const val NOTES_MIN_LINES = 3
private const val NOTES_MAX_LINES = 8

/**
 * What is typed, kept by the field itself so that the cursor and the keyboard's composing text are never moved under
 * the player. [value] replaces it only when it did not come from here, as after the log was read again.
 *
 * It is remembered and never saved. The model holds the draft, and keeps it through a rotation. A saved copy would
 * outlive a killed process, which the model does not, and put private notes into the next account's log or into
 * another game's.
 */
@Composable
private fun rememberTypedText(
    value: String,
    onChange: (String) -> Unit,
): TextFieldState {
    val state = remember { TextFieldState(value) }
    var sent by remember { mutableStateOf(value) }
    val currentOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { typed ->
            if (typed != sent) {
                sent = typed
                currentOnChange(typed)
            }
        }
    }
    LaunchedEffect(value) {
        if (value != sent) {
            sent = value
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    return state
}

/** The hours played, with the unit in the field and how long the main story is under it. */
@Composable
internal fun GameLogHoursField(
    text: String,
    onChange: (String) -> Unit,
    mainStoryHours: Long?,
    problem: String?,
    attempt: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val state = rememberTypedText(text, onChange)
    val focus = remember { FocusRequester() }
    val inView = remember { BringIntoViewRequester() }
    LaunchedEffect(attempt, problem) {
        if (attempt > 0 && problem != null) {
            focus.requestFocus()
            inView.bringIntoView()
        }
    }
    val label = stringResource(Res.string.game_log_hours)
    val unit = stringResource(Res.string.game_log_hours_unit)
    Column(
        modifier = modifier.fillMaxWidth().bringIntoViewRequester(inView),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        GameLogLabel(label, modifier = Modifier.clearAndSetSemantics {})
        GameLogInput(
            state = state,
            description = "$label, $unit",
            enabled = enabled,
            invalid = problem != null,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.focusRequester(focus),
        ) {
            Text(text = unit, style = productType.label, color = textMuted, modifier = Modifier.clearAndSetSemantics {})
        }
        GameLogNote(
            problem = problem,
            hint = mainStoryHours?.let { stringResource(Res.string.game_log_main_story, it.toString()) },
        )
    }
}

/** The private notes, a few lines high, with how much of their limit is used. */
@Composable
internal fun GameLogNotesField(
    text: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val state = rememberTypedText(text, onChange)
    val label = stringResource(Res.string.game_log_notes)
    val hint = stringResource(Res.string.game_log_notes_private)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        GameLogLabel(label, modifier = Modifier.clearAndSetSemantics {}) {
            Text(text = hint, style = productType.caption, color = textMuted)
        }
        GameLogInput(
            state = state,
            description = "$label. $hint",
            enabled = enabled,
            lineLimits = TextFieldLineLimits.MultiLine(NOTES_MIN_LINES, NOTES_MAX_LINES),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLength = GameLogViewModel.MAX_NOTES_LENGTH,
        )
        Text(
            text =
                stringResource(
                    Res.string.library_field_counter,
                    state.text.length,
                    GameLogViewModel.MAX_NOTES_LENGTH,
                ),
            style = productType.caption,
            color = textMuted,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

@Composable
private fun GameLogInput(
    state: TextFieldState,
    description: String,
    enabled: Boolean,
    lineLimits: TextFieldLineLimits,
    keyboard: KeyboardOptions,
    modifier: Modifier = Modifier,
    invalid: Boolean = false,
    maxLength: Int? = null,
    end: @Composable () -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()
    BasicTextField(
        state = state,
        // A field the game's absence locks can still be read and copied.
        readOnly = !enabled,
        inputTransformation = maxLength?.let { InputTransformation.maxLengthTrim(it) },
        lineLimits = lineLimits,
        textStyle = productType.body.copy(color = foreground),
        cursorBrush = SolidColor(accent),
        keyboardOptions = keyboard,
        interactionSource = interactionSource,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = description },
        decorator = { inner ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .logFieldSurface(focused = focused, hovered = hovered && enabled, invalid = invalid)
                        .padding(horizontal = Dimens.space3, vertical = Dimens.space3),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { inner() }
                end()
            }
        },
    )
}
