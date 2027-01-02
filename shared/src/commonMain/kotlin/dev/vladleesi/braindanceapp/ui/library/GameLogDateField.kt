// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import CalendarDays
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LogDates
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_clear
import dev.vladleesi.braindanceapp.resources.game_log_not_set
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.currentLocalDate
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.formatShortDate
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

private val CalendarSize = 16.dp

/**
 * A day of the log, picked in the system's calendar, with a way to take it back. [problem] shows under it, and each
 * [attempt] to save with one brings the focus and the view here.
 */
@Composable
internal fun GameLogDateField(
    held: GameLogDay,
    onChange: (String?) -> Unit,
    problem: String?,
    attempt: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val (label, clearLabel, day) = held
    var picking by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val inView = remember { BringIntoViewRequester() }
    LaunchedEffect(attempt, problem) {
        if (attempt > 0 && problem != null) {
            focus.requestFocus()
            inView.bringIntoView()
        }
    }
    val date = day?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val value = date?.formatShortDate() ?: day ?: stringResource(Res.string.game_log_not_set)
    Column(
        modifier = modifier.fillMaxWidth().bringIntoViewRequester(inView),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        GameLogLabel(label) {
            if (day != null && enabled) {
                GameLogClear(clearLabel, onClear = { onChange(null) })
            }
        }
        GameLogDateButton(
            label = label,
            value = value,
            invalid = problem != null,
            enabled = enabled,
            modifier = Modifier.focusRequester(focus),
            onClick = { picking = true },
        )
        GameLogNote(problem)
    }
    if (picking && enabled) {
        DayPicker(
            request = DayRequest(label, selected = date, earliest = LogDates.earliest, latest = currentLocalDate()),
            onPick = { onChange(it.toString()) },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun GameLogDateButton(
    label: String,
    value: String,
    invalid: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(CornerShapes.row)
                .logFieldSurface(
                    focused = interactionSource.isFocusVisible(),
                    hovered = hovered && enabled,
                    invalid = invalid,
                ).clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics(mergeDescendants = true) { contentDescription = "$label: $value" }
                .padding(horizontal = Dimens.space3, vertical = Dimens.space2),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = value,
            style = productType.label,
            color = foreground,
            modifier = Modifier.weight(1f).clearAndSetSemantics {},
        )
        Icon(CalendarDays, contentDescription = null, tint = textMuted, modifier = Modifier.size(CalendarSize))
    }
}

@Composable
private fun GameLogClear(
    description: String,
    onClear: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Text(
        text = stringResource(Res.string.game_log_clear),
        style = productType.caption.copy(textDecoration = TextDecoration.Underline),
        color = textMuted,
        modifier =
            Modifier
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.thumbnail)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClear,
                ).semantics { contentDescription = description },
    )
}
