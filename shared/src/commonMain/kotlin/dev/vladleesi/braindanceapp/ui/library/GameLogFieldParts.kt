// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.LocalAppColors
import dev.vladleesi.braindanceapp.ui.style.brandInk
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.focus
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.LocalFocusRingColor

private val LabelHeight = 24.dp
private val FieldHeight = 48.dp

/** A field's name, with what goes at the end of its line. Every field's line is as high, so two columns align. */
@Composable
internal fun GameLogLabel(
    text: String,
    modifier: Modifier = Modifier,
    end: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = LabelHeight),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = text, style = productType.label, color = foreground, modifier = Modifier.weight(1f))
        end()
    }
}

/** The line under a field: what is wrong with it, or else its hint. It is announced when a problem appears. */
@Composable
internal fun GameLogNote(
    problem: String?,
    hint: String? = null,
) {
    if (problem != null) {
        LibraryProblemText(problem)
    } else if (hint != null) {
        Text(text = hint, style = productType.caption, color = textMuted)
    }
}

/**
 * The fill and the outline of a field: one dp of the secondary text colour, two of the text colour while it has the
 * focus, and two of the danger colour while what it holds is wrong. The outline is drawn inside, so nothing moves.
 */
@Composable
internal fun Modifier.logFieldSurface(
    focused: Boolean,
    hovered: Boolean,
    invalid: Boolean = false,
): Modifier {
    val color =
        when {
            invalid -> danger
            focused || hovered -> foreground
            else -> textMuted
        }
    val width = if (focused || invalid) Dimens.focusStroke else Dimens.one
    return heightIn(min = FieldHeight).background(control, CornerShapes.row).border(width, color, CornerShapes.row)
}

/** Draws the focus ring in [content] in the dark ink on the light theme, where cyan is under 3 to 1. */
@Composable
internal fun GameLogFocusRing(content: @Composable () -> Unit) {
    val color = if (LocalAppColors.current.isLight) brandInk else focus
    CompositionLocalProvider(LocalFocusRingColor provides color, content = content)
}
