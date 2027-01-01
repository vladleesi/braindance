// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LogVerdict
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_verdict
import dev.vladleesi.braindanceapp.resources.game_log_verdict_hint
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import org.jetbrains.compose.resources.stringResource

private val FaceSize = 24.dp
private val TileHeight = 64.dp
private val WideTileHeight = 72.dp

/** The narrowest a tile gets, times the text size, before the four go in two rows. */
private val TileMinWidth = 68.dp

/** The four verdicts, of which at most one is on: a second press takes it off. */
@Composable
internal fun GameLogVerdicts(
    chosen: LogVerdict?,
    onChoose: (LogVerdict) -> Unit,
    wide: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        GameLogLabel(stringResource(Res.string.game_log_verdict)) {
            Text(
                text = stringResource(Res.string.game_log_verdict_hint),
                style = productType.caption,
                color = textMuted,
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = if (wide) Dimens.space2 else Dimens.space2 - Dimens.micro
            val tile = TileMinWidth * LocalDensity.current.fontScale
            val all = LogVerdict.entries.size
            val columns = if (maxWidth >= tile * all + gap * (all - 1)) all else all / 2
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                LogVerdict.entries.chunked(columns).forEach { row ->
                    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(gap)) {
                        row.forEach { verdict ->
                            GameLogVerdictTile(
                                verdict = verdict,
                                isOn = verdict == chosen,
                                enabled = enabled,
                                onPress = { onChoose(verdict) },
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .heightIn(min = if (wide) WideTileHeight else TileHeight),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameLogVerdictTile(
    verdict: LogVerdict,
    isOn: Boolean,
    enabled: Boolean,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val content = if (isOn) inverseText else foreground
    Column(
        modifier =
            modifier
                .focusRing(interactionSource.isFocusVisible(), CornerShapes.row)
                .clip(CornerShapes.row)
                .background(if (isOn) inverse else control)
                .toggleable(
                    value = isOn,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Checkbox,
                    onValueChange = { onPress() },
                ).padding(horizontal = Dimens.micro, vertical = Dimens.space2)
                .alpha(if (enabled) 1f else VERDICT_DISABLED_ALPHA),
        verticalArrangement = Arrangement.spacedBy(Dimens.space1, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(verdict.icon, contentDescription = null, tint = content, modifier = Modifier.size(FaceSize))
        Text(
            text = verdict.label(),
            style = productType.caption.copy(fontWeight = FontWeight.Medium),
            color = content,
            textAlign = TextAlign.Center,
        )
    }
}

private const val VERDICT_DISABLED_ALPHA = 0.6f
