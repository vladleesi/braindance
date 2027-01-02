// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import Plus
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LogVerdict
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_add
import dev.vladleesi.braindanceapp.resources.game_log_edit
import dev.vladleesi.braindanceapp.resources.game_log_hours_short
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.Pencil
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import dev.vladleesi.braindanceapp.utils.placeholder
import dev.vladleesi.braindanceapp.utils.placeholderSemantics
import org.jetbrains.compose.resources.stringResource

private val VerdictSize = 18.dp
private val ActionSize = 16.dp
private val DashLength = 4.dp
private const val PART_SEPARATOR = " \u00B7 "

/**
 * The pill that sums up the player's log and opens the editor: the verdict, the hours, and the platform, or with none
 * of them an offer to add them, in a dashed outline.
 */
@Composable
internal fun GameLogLine(
    line: LogLine,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val parts =
        listOfNotNull(
            line.verdict?.label(),
            line.hours?.let { stringResource(Res.string.game_log_hours_short, it) },
            line.platform,
        )
    val description =
        if (parts.isEmpty()) null else stringResource(Res.string.game_log_edit, parts.joinToString(PART_SEPARATOR))
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier =
            modifier
                .heightIn(min = Dimens.touchMin)
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.pill)
                .clip(CornerShapes.pill)
                .pillOutline(textMuted, dashed = parts.isEmpty())
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { if (description != null) contentDescription = description }
                .padding(horizontal = Dimens.space4 - Dimens.micro, vertical = Dimens.space2 - Dimens.micro),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        line.verdict?.let {
            Icon(it.icon, contentDescription = null, tint = foreground, modifier = Modifier.size(VerdictSize))
        }
        GameLogLineWords(
            parts = parts,
            // The description above already says them.
            modifier =
                Modifier.weight(1f, fill = false).then(
                    if (description == null) Modifier else Modifier.clearAndSetSemantics {},
                ),
        )
        Icon(
            imageVector = if (parts.isEmpty()) Plus else Pencil,
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(ActionSize),
        )
    }
}

// The outline is half clipped away by the pill's own clip, so it is drawn at twice its width.
private fun Modifier.pillOutline(
    color: Color,
    dashed: Boolean,
): Modifier =
    drawBehind {
        val dash = DashLength.toPx()
        drawOutline(
            outline = CornerShapes.pill.createOutline(size, layoutDirection, this),
            color = color,
            style =
                Stroke(
                    width = Dimens.one.toPx() * 2,
                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(dash, dash)) else null,
                ),
        )
    }

@Composable
private fun GameLogLineWords(
    parts: List<String>,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier) {
        Text(
            text = parts.firstOrNull() ?: stringResource(Res.string.game_log_add),
            style =
                productType.label.copy(
                    fontWeight = if (parts.isEmpty()) FontWeight.Normal else FontWeight.SemiBold,
                ),
            color = foreground,
            modifier = Modifier.weight(1f, fill = false),
        )
        parts.drop(1).forEach {
            Text(
                text = PART_SEPARATOR + it,
                style = productType.label.copy(fontWeight = FontWeight.Normal),
                color = textMuted,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

/**
 * The room a collected game's line takes, kept while the details load so that nothing under it moves when the line
 * arrives. It [shimmer]s when the page's other places do.
 */
@Composable
internal fun GameLogLinePlace(shimmer: Boolean) {
    GameLogLine(
        line = LogLine(),
        onClick = {},
        modifier =
            if (shimmer) {
                Modifier.placeholder(visible = true, shape = CornerShapes.pill)
            } else {
                Modifier.alpha(0f).placeholderSemantics()
            },
    )
}

@Preview
@Composable
internal fun GameLogLinePreview() {
    BraindanceTheme {
        Column(Modifier.background(surface).padding(Dimens.space4), Arrangement.spacedBy(Dimens.space3)) {
            GameLogLine(LogLine(LogVerdict.Liked, "12.5", null), onClick = {})
            GameLogLine(LogLine(), onClick = {})
            GameLogLinePlace(shimmer = true)
        }
    }
}

@Preview
@Composable
internal fun GameLogLineLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Column(Modifier.background(surface).padding(Dimens.space4), Arrangement.spacedBy(Dimens.space3)) {
            GameLogLine(LogLine(LogVerdict.Loved, null, "PlayStation 5"), onClick = {})
            GameLogLine(LogLine(), onClick = {})
        }
    }
}
