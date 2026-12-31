// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.AchievementWord
import dev.vladleesi.braindanceapp.data.library.EditionOption
import dev.vladleesi.braindanceapp.data.library.EditionRow
import dev.vladleesi.braindanceapp.data.library.LogDates
import dev.vladleesi.braindanceapp.ui.library.GameLogState
import dev.vladleesi.braindanceapp.ui.library.GameLogViewModel
import dev.vladleesi.braindanceapp.ui.library.LogLine
import dev.vladleesi.braindanceapp.utils.currentLocalDate
import kotlin.js.JsExport

/** The line under a game's buttons: the parts of its log to show, all null when none is filled in. */
@JsExport
class LogLineView internal constructor(
    line: LogLine,
) {
    val verdict: String? = line.verdict?.name
    val hours: String? = line.hours
    val platform: String? = line.platform
}

@JsExport
class LogEditionView internal constructor(
    edition: EditionOption,
) {
    val id: String = edition.id.toString()
    val name: String = edition.name
    val year: Int? = edition.year
}

@JsExport
class LogPlatformView internal constructor(
    val id: Int,
    val name: String,
)

/**
 * The log editor: [kind] is `Closed`, `Opening`, `Failed` or `Open`, and [problem] a shared `LogProblem`. [savedCount]
 * grows with each save, so that the page says so once. [form] is there while the editor is open.
 */
@JsExport
class GameLogView internal constructor(
    state: GameLogState,
) {
    val kind: String
    val savedCount: Int
    val name: String?
    val coverUrl: String?
    val problem: String?
    val form: GameLogForm?

    init {
        val closed = state as? GameLogState.Closed
        val game =
            when (state) {
                is GameLogState.Closed -> null
                is GameLogState.Opening -> state.game
                is GameLogState.Failed -> state.game
                is GameLogState.Open -> state.game
            }
        kind =
            when (state) {
                is GameLogState.Closed -> "Closed"
                is GameLogState.Opening -> "Opening"
                is GameLogState.Failed -> "Failed"
                is GameLogState.Open -> "Open"
            }
        savedCount = closed?.savedCount ?: 0
        name = game?.name
        coverUrl = game?.coverUrl
        problem = ((state as? GameLogState.Failed)?.problem ?: (state as? GameLogState.Open)?.problem)?.name
        form = (state as? GameLogState.Open)?.let(::GameLogForm)
    }
}

/**
 * The fields of the open editor. [edition] is the name of the one the log belongs to, when there is nothing to choose.
 * [editions] are the choices after the base game, with [editionId] the chosen one and [unlistedEditionId] the saved one
 * the page no longer lists. [places] are offered for the kind of copy, none for a kind without them. A date is empty
 * when it is not set.
 */
@JsExport
class GameLogForm internal constructor(
    open: GameLogState.Open,
) {
    private val log = open.draft.edited
    private val row = open.edition

    val verdict: String? = log.verdict?.name
    val status: String? = log.status?.apiName
    val edition: LogEditionView? = (row as? EditionRow.Fixed)?.let { LogEditionView(it.edition) }
    val editions: Array<LogEditionView>? =
        (row as? EditionRow.Choice)?.editions?.map(::LogEditionView)?.toTypedArray()
    val editionId: String? = (row as? EditionRow.Choice)?.chosen?.toString()
    val unlistedEditionId: String? = (row as? EditionRow.Choice)?.unlisted?.toString()
    val copyKind: String? = log.copyKind?.name
    val places: Array<String> = open.places.map { it.name }.toTypedArray()
    val chosenPlaces: Array<String> = log.chosenPlaces.map { it.name }.toTypedArray()
    val platforms: Array<LogPlatformView> =
        open.game.platforms
            .map { LogPlatformView(checkNotNull(it.id), checkNotNull(it.name)) }
            .toTypedArray()
    val platformId: Int? = log.platformId
    val hours: String = open.draft.hoursText
    val mainStoryHours: Int? = open.game.mainStoryHours?.toInt()
    val startedOn: String = log.startedOn.orEmpty()
    val finishedOn: String = log.finishedOn.orEmpty()

    /** The first day a date field takes. */
    val firstDay: String = LogDates.earliest.toString()

    /** The last day a date field takes, read each time so that it is right after midnight too. */
    val lastDay: String get() = currentLocalDate().toString()
    val allAchievements: Boolean = log.allAchievements
    val platinum: Boolean = open.achievements == AchievementWord.Platinum
    val notes: String = log.notes
    val notesLimit: Int = GameLogViewModel.MAX_NOTES_LENGTH
    val saving: Boolean = open.saving
    val confirmingDiscard: Boolean = open.confirmingDiscard

    /** The question is about removing the game, not only about closing: its answer also takes the game out. */
    val removes: Boolean = open.removesOnDiscard

    /** To say instead of the usual words when closing. */
    val saveUnknown: Boolean = open.isSaveUnknown && !open.removesOnDiscard
}
