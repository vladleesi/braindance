// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.vladleesi.braindanceapp.data.library.CopyKind
import dev.vladleesi.braindanceapp.data.library.CopyPlace
import dev.vladleesi.braindanceapp.data.library.EditionRow
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_base_game
import dev.vladleesi.braindanceapp.resources.game_log_clear_finished
import dev.vladleesi.braindanceapp.resources.game_log_clear_started
import dev.vladleesi.braindanceapp.resources.game_log_copy
import dev.vladleesi.braindanceapp.resources.game_log_edition
import dev.vladleesi.braindanceapp.resources.game_log_edition_unlisted
import dev.vladleesi.braindanceapp.resources.game_log_finished
import dev.vladleesi.braindanceapp.resources.game_log_included_in
import dev.vladleesi.braindanceapp.resources.game_log_not_set
import dev.vladleesi.braindanceapp.resources.game_log_owned_on
import dev.vladleesi.braindanceapp.resources.game_log_platform_unlisted
import dev.vladleesi.braindanceapp.resources.game_log_played_on
import dev.vladleesi.braindanceapp.resources.game_log_started
import dev.vladleesi.braindanceapp.resources.game_log_status
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource

/** The fields that sit in two columns, in the web app's order. */
@Composable
internal fun gameLogCells(
    state: GameLogState.Open,
    actions: GameLogActions,
    wide: Boolean,
    attempt: Int,
): List<GameLogCell> {
    val enabled = !state.isGameGone && !state.saving
    return listOfNotNull(
        state.edition?.let { editionCell(it, actions, wide, enabled) },
        statusCell(state, actions, wide, enabled),
        copyCell(state, actions, wide, enabled),
        state.places.takeIf { it.isNotEmpty() }?.let { placesCell(state, it, actions, wide, enabled) },
        platformCell(state, actions, wide, enabled),
        hoursCell(state, actions, attempt, enabled),
        startedCell(state, actions, attempt, enabled),
        finishedCell(state, actions, attempt, enabled),
    )
}

@Composable
private fun editionCell(
    row: EditionRow,
    actions: GameLogActions,
    wide: Boolean,
    enabled: Boolean,
): GameLogCell {
    val label = stringResource(Res.string.game_log_edition)
    return when (row) {
        is EditionRow.Fixed ->
            GameLogCell("edition") { modifier ->
                Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                    GameLogLabel(label)
                    Text(
                        text = row.edition.name,
                        style = productType.label,
                        color = foreground,
                        modifier = Modifier.padding(vertical = Dimens.space2),
                    )
                }
            }
        is EditionRow.Choice -> {
            val options = editionOptions(row, actions)
            GameLogCell("edition") { modifier ->
                GameLogChoiceField(
                    label = label,
                    value = options.firstOrNull { it.isSelected }?.label.orEmpty(),
                    options = options,
                    wide = wide,
                    enabled = enabled,
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun editionOptions(
    row: EditionRow.Choice,
    actions: GameLogActions,
): List<GameLogOption> {
    val base =
        GameLogOption(
            label = stringResource(Res.string.game_log_base_game),
            isSelected = row.chosen == null,
            onChoose = { actions.onEdition(null) },
        )
    val names = row.editions.groupingBy { it.name }.eachCount()
    val listed =
        row.editions.map { edition ->
            val year = edition.year.takeIf { (names[edition.name] ?: 0) > 1 }
            GameLogOption(
                label = if (year == null) edition.name else "${edition.name} ($year)",
                isSelected = row.chosen == edition.id,
                onChoose = { actions.onEdition(edition.id) },
            )
        }
    val unlisted =
        row.unlisted?.let { id ->
            GameLogOption(
                label = stringResource(Res.string.game_log_edition_unlisted),
                isSelected = row.chosen == id,
                onChoose = { actions.onEdition(id) },
            )
        }
    return listOf(base) + listed + listOfNotNull(unlisted)
}

@Composable
private fun statusCell(
    state: GameLogState.Open,
    actions: GameLogActions,
    wide: Boolean,
    enabled: Boolean,
): GameLogCell {
    val label = stringResource(Res.string.game_log_status)
    val chosen = state.draft.edited.status
    val options =
        LogStatuses.map { status ->
            GameLogOption(
                label = status.label(),
                isSelected = chosen == status,
                onChoose = { actions.onStatus(status) },
                icon = status.icon(),
            )
        }
    val value = chosen?.label() ?: stringResource(Res.string.game_log_not_set)
    return GameLogCell("status") { modifier ->
        GameLogChoiceField(label, value, options, wide, modifier, enabled)
    }
}

/** The collection's statuses, in the menus' order. */
private val LogStatuses =
    listOf(
        LibraryStatus.Playing,
        LibraryStatus.Completed,
        LibraryStatus.Backlog,
        LibraryStatus.Paused,
        LibraryStatus.Dropped,
    )

@Composable
private fun copyCell(
    state: GameLogState.Open,
    actions: GameLogActions,
    wide: Boolean,
    enabled: Boolean,
): GameLogCell {
    val label = stringResource(Res.string.game_log_copy)
    val notSet = stringResource(Res.string.game_log_not_set)
    val saved = state.draft.edited.copy
    val kind = state.draft.edited.copyKind
    // Choosing "Not set" presses the chosen kind again, which takes the copy away.
    val none = GameLogOption(notSet, isSelected = saved == null, onChoose = { kind?.let(actions.onCopyKind) })
    val kinds =
        CopyKind.entries.map { option ->
            GameLogOption(
                label = option.label(),
                isSelected = kind == option,
                onChoose = { if (kind != option) actions.onCopyKind(option) },
            )
        }
    val value = kind?.label() ?: saved?.kind ?: notSet
    return GameLogCell("copy") { modifier ->
        GameLogChoiceField(label, value, listOf(none) + kinds, wide, modifier, enabled)
    }
}

@Composable
private fun placesCell(
    state: GameLogState.Open,
    places: List<CopyPlace>,
    actions: GameLogActions,
    wide: Boolean,
    enabled: Boolean,
): GameLogCell {
    val label =
        stringResource(
            if (state.draft.edited.copyKind == CopyKind.Subscription) {
                Res.string.game_log_included_in
            } else {
                Res.string.game_log_owned_on
            },
        )
    val options =
        places.map { place ->
            GameLogOption(
                label = place.label(),
                isSelected = place in state.draft.edited.chosenPlaces,
                onChoose = { actions.onPlace(place) },
            )
        }
    val value =
        options
            .filter { it.isSelected }
            .joinToString(", ") { it.label }
            .ifEmpty { stringResource(Res.string.game_log_not_set) }
    return GameLogCell("places") { modifier ->
        GameLogChoiceField(label, value, options, wide, modifier, enabled, multiple = true)
    }
}

/** Null for a game no platform is known of, with none saved. */
@Composable
private fun platformCell(
    state: GameLogState.Open,
    actions: GameLogActions,
    wide: Boolean,
    enabled: Boolean,
): GameLogCell? {
    val chosen = state.draft.edited.platformId
    val platforms = state.game.platforms
    if (platforms.isEmpty() && chosen == null) return null
    val label = stringResource(Res.string.game_log_played_on)
    val notSet = stringResource(Res.string.game_log_not_set)
    val none =
        GameLogOption(notSet, isSelected = chosen == null, onChoose = { chosen?.let(actions.onPlatform) })
    val listed =
        platforms.mapNotNull { platform ->
            val id = platform.id ?: return@mapNotNull null
            GameLogOption(
                label = platform.name.orEmpty(),
                isSelected = chosen == id,
                onChoose = { if (chosen != id) actions.onPlatform(id) },
            )
        }
    val unlisted =
        chosen
            ?.takeIf { id -> platforms.none { it.id == id } }
            ?.let {
                GameLogOption(stringResource(Res.string.game_log_platform_unlisted), isSelected = true, onChoose = {})
            }
    val options = listOf(none) + listed + listOfNotNull(unlisted)
    val value = options.firstOrNull { it.isSelected }?.label ?: notSet
    return GameLogCell("platform") { modifier ->
        GameLogChoiceField(label, value, options, wide, modifier, enabled)
    }
}

private fun hoursCell(
    state: GameLogState.Open,
    actions: GameLogActions,
    attempt: Int,
    enabled: Boolean,
) = GameLogCell("hours") { modifier ->
    val problem = state.problem.takeIf { it == LogProblem.Hours }
    GameLogHoursField(
        text = state.draft.hoursText,
        onChange = actions.onHours,
        mainStoryHours = state.game.mainStoryHours,
        problem = problem?.text(),
        attempt = attempt,
        modifier = modifier,
        enabled = enabled,
    )
}

private fun startedCell(
    state: GameLogState.Open,
    actions: GameLogActions,
    attempt: Int,
    enabled: Boolean,
) = GameLogCell("started") { modifier ->
    val problem = state.problem.takeIf { it == LogProblem.StartOutOfRange }
    GameLogDateField(
        held =
            GameLogDay(
                label = stringResource(Res.string.game_log_started),
                clearLabel = stringResource(Res.string.game_log_clear_started),
                day = state.draft.edited.startedOn,
            ),
        onChange = actions.onStartedOn,
        problem = problem?.text(),
        attempt = attempt,
        modifier = modifier,
        enabled = enabled,
    )
}

private fun finishedCell(
    state: GameLogState.Open,
    actions: GameLogActions,
    attempt: Int,
    enabled: Boolean,
) = GameLogCell("finished") { modifier ->
    val problem =
        state.problem.takeIf { it == LogProblem.FinishOutOfRange || it == LogProblem.FinishBeforeStart }
    GameLogDateField(
        held =
            GameLogDay(
                label = stringResource(Res.string.game_log_finished),
                clearLabel = stringResource(Res.string.game_log_clear_finished),
                day = state.draft.edited.finishedOn,
            ),
        onChange = actions.onFinishedOn,
        problem = problem?.text(),
        attempt = attempt,
        modifier = modifier,
        enabled = enabled,
    )
}
