// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import Close
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_caption
import dev.vladleesi.braindanceapp.resources.game_log_close_editor
import dev.vladleesi.braindanceapp.resources.game_log_load_failed
import dev.vladleesi.braindanceapp.resources.game_log_loading
import dev.vladleesi.braindanceapp.resources.game_log_retry
import dev.vladleesi.braindanceapp.system.windowHeight
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.accent
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.stringResource

private val CoverWidth = 42.dp
private val CoverHeight = 56.dp
private val StateHeight = 192.dp
private val CloseIconSize = 20.dp
private val SpinnerSize = 32.dp
private const val CAPTION_TRACKING = 0.16
private const val NAME_LINES = 2

/** Below this much height, times the text size, the whole editor scrolls instead of keeping its ends in view. */
private val PinnedMinHeight = 480.dp

/** What the editor holds in every state: who it is about, and then the fields, a question, or why there are none. */
@Composable
internal fun GameLogPanel(
    state: GameLogState,
    actions: GameLogActions,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val game = state.game() ?: return
    val gutter = if (wide) Dimens.space6 else Dimens.space4
    val pinned = windowHeight() >= PinnedMinHeight * LocalDensity.current.fontScale
    val scroll = rememberScrollState()
    Column(modifier = if (pinned) modifier else modifier.verticalScroll(scroll)) {
        GameLogHeader(game, onClose = actions.onClose, gutter = gutter, wide = wide)
        val body = if (pinned) Modifier.weight(1f, fill = false).verticalScroll(scroll) else Modifier
        when (state) {
            is GameLogState.Opening -> GameLogOpening(body.padding(horizontal = gutter))
            is GameLogState.Failed -> GameLogFailed(state.problem, actions.onRetry, body.padding(horizontal = gutter))
            is GameLogState.Open ->
                if (state.confirmingDiscard) {
                    GameLogQuestion(state, actions, body.padding(horizontal = gutter))
                } else {
                    // Keyed, so that nothing a field holds passes from one game's log to another's.
                    key(state.game.id) { GameLogForm(state, actions, wide, gutter, body) }
                }
            is GameLogState.Closed -> Unit
        }
    }
}

@Composable
private fun GameLogHeader(
    game: LogGame,
    onClose: () -> Unit,
    gutter: Dp,
    wide: Boolean,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = gutter, end = gutter - Dimens.space2)
                .padding(top = if (wide) Dimens.space6 else 0.dp, bottom = Dimens.space4),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (game.coverUrl.isNotBlank()) {
            AsyncImage(
                model = game.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(CoverWidth, CoverHeight).clip(CornerShapes.thumbnail).background(control),
            )
        }
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(
                text = stringResource(Res.string.game_log_caption).uppercase(),
                style = productType.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = CAPTION_TRACKING.em),
                color = textMuted,
            )
            Text(
                text = game.name,
                style = productType.h2Mobile,
                color = foreground,
                maxLines = NAME_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onClose, modifier = Modifier.size(Dimens.touchMin)) {
            Icon(
                imageVector = Close,
                contentDescription = stringResource(Res.string.game_log_close_editor),
                tint = foreground,
                modifier = Modifier.size(CloseIconSize),
            )
        }
    }
}

@Composable
private fun GameLogOpening(modifier: Modifier) {
    GameLogNotYet(modifier) {
        CircularProgressIndicator(color = accent, modifier = Modifier.size(SpinnerSize))
        Text(text = stringResource(Res.string.game_log_loading), style = productType.body, color = textMuted)
    }
}

@Composable
private fun GameLogFailed(
    problem: LogProblem,
    onRetry: () -> Unit,
    modifier: Modifier,
) {
    GameLogNotYet(modifier) {
        Text(
            text =
                if (problem == LogProblem.Network) {
                    problem.text()
                } else {
                    stringResource(Res.string.game_log_load_failed)
                },
            style = productType.body,
            color = foreground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        TonalButton(onClick = onRetry) { Text(stringResource(Res.string.game_log_retry), style = productType.label) }
    }
}

@Composable
private fun GameLogNotYet(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = StateHeight).padding(bottom = Dimens.space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.space4, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}
