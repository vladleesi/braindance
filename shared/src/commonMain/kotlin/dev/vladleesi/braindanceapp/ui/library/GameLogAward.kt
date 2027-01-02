// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import Check
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.AchievementWord
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_achievements
import dev.vladleesi.braindanceapp.resources.game_log_all_achievements_hint
import dev.vladleesi.braindanceapp.resources.game_log_all_achievements_name
import dev.vladleesi.braindanceapp.resources.game_log_platinum
import dev.vladleesi.braindanceapp.resources.game_log_platinum_hint
import dev.vladleesi.braindanceapp.resources.game_log_platinum_name
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.brandInk
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.Trophy
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.ui.style.trailYellow
import dev.vladleesi.braindanceapp.utils.focusRing
import dev.vladleesi.braindanceapp.utils.isFocusVisible
import org.jetbrains.compose.resources.stringResource

private val TrophySize = 20.dp
private val TickBoxSize = 20.dp
private val TickSize = 12.dp
private val AwardHeight = 56.dp

/** A figure, not a word to translate. The web's string generator takes no percent sign, so it stays out of the file. */
private const val ALL_ACHIEVEMENTS = "100%"

/** The switch for every trophy or achievement earned, in the words of the platform played on. */
@Composable
internal fun GameLogAward(
    word: AchievementWord,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val platinum = word == AchievementWord.Platinum
    val name =
        if (platinum) {
            stringResource(Res.string.game_log_platinum_name)
        } else {
            stringResource(Res.string.game_log_all_achievements_name, ALL_ACHIEVEMENTS)
        }
    val interactionSource = remember { MutableInteractionSource() }
    val content = if (isOn) brandInk else foreground
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        GameLogLabel(stringResource(Res.string.game_log_achievements))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = AwardHeight)
                    .focusRing(interactionSource.isFocusVisible(), CornerShapes.row)
                    .clip(CornerShapes.row)
                    .background(if (isOn) trailYellow else control)
                    .toggleable(
                        value = isOn,
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        enabled = enabled,
                        role = Role.Switch,
                        onValueChange = onChange,
                    ).semantics(mergeDescendants = true) { contentDescription = name }
                    .padding(horizontal = Dimens.space3, vertical = Dimens.space2),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space3 - Dimens.micro),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Trophy, contentDescription = null, tint = content, modifier = Modifier.size(TrophySize))
            Column(Modifier.weight(1f).clearAndSetSemantics {}) {
                Text(
                    text = if (platinum) stringResource(Res.string.game_log_platinum) else ALL_ACHIEVEMENTS,
                    style = productType.label.copy(fontWeight = FontWeight.SemiBold),
                    color = content,
                )
                Text(
                    text =
                        stringResource(
                            if (platinum) {
                                Res.string.game_log_platinum_hint
                            } else {
                                Res.string.game_log_all_achievements_hint
                            },
                        ),
                    style = productType.caption,
                    color = if (isOn) brandInk else textMuted,
                )
            }
            GameLogTick(isOn)
        }
    }
}

@Composable
private fun GameLogTick(isOn: Boolean) {
    Box(
        modifier =
            Modifier
                .size(TickBoxSize)
                .clip(CornerShapes.thumbnail)
                .then(
                    if (isOn) {
                        Modifier.background(brandInk)
                    } else {
                        Modifier.border(Dimens.focusStroke, textMuted, CornerShapes.thumbnail)
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (isOn) {
            Icon(Check, contentDescription = null, tint = trailYellow, modifier = Modifier.size(TickSize))
        }
    }
}
