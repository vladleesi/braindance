// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_added_on
import dev.vladleesi.braindanceapp.resources.library_card_with_adult
import dev.vladleesi.braindanceapp.resources.library_card_with_label
import org.jetbrains.compose.resources.stringResource

/**
 * What a screen reader says for a game on a Library page: "{title}, Adult, {label}, Added Dec 14". Each part that the
 * page does not have is left out, so a card says no date.
 */
@Composable
internal fun libraryGameName(
    title: String,
    adult: Boolean,
    label: String?,
    added: String? = null,
): String {
    var name = title
    if (adult) name = stringResource(Res.string.library_card_with_adult, name)
    if (label != null) name = stringResource(Res.string.library_card_with_label, name, label)
    if (added != null) {
        name =
            stringResource(Res.string.library_card_with_label, name, stringResource(Res.string.library_added_on, added))
    }
    return name
}

/**
 * Makes a game on a Library page one button, for a card and a row alike. A tap runs [onTap], and a long press, with a
 * buzz, opens the picker through [onQuickAction], which a screen reader's action menu offers as [actionLabel] too, so
 * nothing sits over the cover. The node is named [name] and has nothing under it, and [quickActionFocus] is what the
 * picker gives focus back to.
 */
@Composable
@Suppress("LongParameterList")
internal fun Modifier.libraryGameButton(
    name: String,
    actionLabel: String,
    interactionSource: MutableInteractionSource,
    quickActionFocus: FocusRequester,
    onQuickAction: () -> Unit,
    onTap: () -> Unit,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val openPicker = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onQuickAction()
    }
    return focusRequester(quickActionFocus)
        .pointerHoverIcon(PointerIcon.Hand)
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onLongClickLabel = actionLabel,
            onLongClick = openPicker,
            onClick = onTap,
        ).clearAndSetSemantics {
            contentDescription = name
            customActions =
                listOf(
                    CustomAccessibilityAction(actionLabel) {
                        onQuickAction()
                        true
                    },
                )
        }
}
