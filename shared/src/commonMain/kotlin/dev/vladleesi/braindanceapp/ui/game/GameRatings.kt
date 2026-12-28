// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.badge_adult
import dev.vladleesi.braindanceapp.resources.game_score_accessibility
import dev.vladleesi.braindanceapp.ui.components.Tag
import dev.vladleesi.braindanceapp.ui.components.label
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.canvas
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.placeholder
import dev.vladleesi.braindanceapp.utils.placeholderSemantics
import org.jetbrains.compose.resources.stringResource

private val DividerHeightDesktop = 36.dp
private val DividerHeightCompact = 32.dp

/**
 * The game's status, such as Early access, and the Adult mark, as neutral outlined badges. They sit above the title.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GameStatusBadges(
    badges: List<GameBadge>,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false,
) {
    val labels =
        badges.mapNotNull { badge ->
            when (badge) {
                is GameBadge.Status -> badge.label
                GameBadge.Adult -> Res.string.badge_adult
                is GameBadge.Score -> null
            }
        }
    if (labels.isEmpty()) return
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        labels.forEach { label ->
            Tag(
                text = stringResource(label),
                color = foreground,
                modifier = Modifier.placeholder(placeholder, CornerShapes.pill),
            )
        }
    }
}

/**
 * The critics' and players' scores as italic numbers with a lowercase caption beside each ("83 critics score"), a
 * hairline between two. A single score is shown alone. There are no rings and no color: the number is the data.
 */
@Composable
internal fun GameScores(
    scores: List<GameBadge.Score>,
    compact: Boolean,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false,
) {
    if (scores.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        scores.forEachIndexed { index, score ->
            if (index > 0) {
                Spacer(
                    Modifier
                        .width(Dimens.one)
                        .height(if (compact) DividerHeightCompact else DividerHeightDesktop)
                        .background(line),
                )
            }
            Score(score = score, compact = compact, placeholder = placeholder)
        }
    }
}

@Composable
private fun Score(
    score: GameBadge.Score,
    compact: Boolean,
    placeholder: Boolean,
) {
    val label = stringResource(score.label)
    val description = stringResource(Res.string.game_score_accessibility, label, score.score)
    Row(
        modifier =
            if (placeholder) {
                Modifier.placeholderSemantics()
            } else {
                Modifier.clearAndSetSemantics { text = AnnotatedString(description) }
            },
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = score.score.toString(),
            style = if (compact) productType.scoreMobile else productType.score,
            color = foreground,
            modifier = Modifier.placeholder(visible = placeholder, shape = CornerShapes.small),
        )
        // As wide as its longest word, so "critics score" stacks on two lines and never breaks inside a word.
        Text(
            text = label.lowercase(),
            style = productType.caption,
            color = textMuted,
            modifier = Modifier.width(IntrinsicSize.Min),
        )
    }
}

private const val PREVIEW_CRITIC_SCORE = 83
private const val PREVIEW_PLAYER_SCORE = 89

@Preview
@Composable
internal fun GameScoresPreview() {
    BraindanceTheme {
        Column(Modifier.background(canvas), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            GameStatusBadges(listOf(GameBadge.Status.EarlyAccess))
            GameScores(
                scores =
                    listOf(
                        GameBadge.Score(ScoreLabel.Critic, PREVIEW_CRITIC_SCORE),
                        GameBadge.Score(ScoreLabel.User, PREVIEW_PLAYER_SCORE),
                    ),
                compact = false,
            )
        }
    }
}
