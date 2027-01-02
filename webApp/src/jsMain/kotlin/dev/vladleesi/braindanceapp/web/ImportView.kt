// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.RecentImport
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.library.ImportQuestion
import dev.vladleesi.braindanceapp.ui.library.ImportState
import dev.vladleesi.braindanceapp.ui.library.ImportUndoState
import dev.vladleesi.braindanceapp.ui.library.ImportedGame
import kotlin.js.JsExport

/** A game of the review: [kind] is `Add`, `Owned` or `LeftOut`. */
@JsExport
class ImportRowView internal constructor(
    val game: GameCard,
    val status: String?,
    val kind: String,
    val leavesWishlist: Boolean,
    /** What the file or list says about the game, or null for a picked one. */
    val imported: ImportedGameView?,
)

/** What the rows of one game say together, joined from [plays] rows. */
@JsExport
class ImportedGameView internal constructor(
    game: ImportedGame,
) {
    val plays: Int = game.plays
    val rating: String? = game.verdict
    val hours: Double? = game.hours
    val platformId: Int? = game.platformId
    val startedOn: String? = game.startedOn
    val finishedOn: String? = game.finishedOn
    val hasNotes: Boolean = game.notes != null
    val notesLeftOut: Boolean = game.notesLeftOut
    val datesDropped: Boolean = game.datesDropped
    val ownedKind: String? = game.ownedCopy?.kind
    val ownedPlaces: Array<String> =
        game.ownedCopy
            ?.places
            .orEmpty()
            .toTypedArray()
    val allAchievements: Boolean = game.allAchievements
    val bringsSomething: Boolean = game.bringsSomething
}

/** A title to choose a game for: [result] is `choose`, `not_found` or `unavailable`. */
@JsExport
class ImportQuestionView internal constructor(
    question: ImportQuestion,
) {
    val row: Int = question.row
    val title: String? = question.title
    val rows: Int = question.rows
    val result: String = question.result
    val games: Array<GameCard> = question.games.toCards()
    val choice: GameCard? = question.choice?.toCard()
    val leftOut: Boolean = question.leftOut
}

/** Where [games] of the added and moved games were sent: [status], the server's name. */
@JsExport
class ImportPlaceView internal constructor(
    val status: String,
    val games: Int,
)

/** A game that did not get in. [code] is the server's reason, and null when it can be tried again. */
@JsExport
class ImportFailedView internal constructor(
    val game: GameCard,
    val code: String?,
)

/** An import the account made lately. [undoUntil] is null when it cannot be undone. */
@JsExport
class RecentImportView internal constructor(
    recent: RecentImport,
) {
    val id: String = recent.id
    val createdAt: String = recent.createdAt
    val added: Int = recent.added

    /** Games that were on the wishlist or in the library and were changed. */
    val changed: Int = recent.moved + recent.updated
    val undoUntil: String? = recent.undoUntil
    val undoStarted: Boolean = recent.undoStarted
}

/** How the undo of [importId] is going. The counts mean nothing while [answered] is false. */
@JsExport
class ImportUndoView internal constructor(
    state: ImportUndoState,
) {
    val importId: String = state.importId
    val running: Boolean = state.running
    val answered: Boolean = state.progress != null
    val done: Boolean = state.progress?.done == true
    val undone: Int = state.progress?.undone ?: 0
    val kept: Int = state.progress?.kept ?: 0
    val remaining: Int = state.progress?.remaining ?: 0

    /** The names of kept games that are in the library, and of those the player had removed. */
    val stayed: Array<String> = state.keptNames(isRemoved = false)
    val removed: Array<String> = state.keptNames(isRemoved = true)
    val unavailable: Boolean = state.unavailable
    val unsure: Boolean = state.unsure
    val stop: String? = state.stop?.name
    val retryAt: Double? = state.retryAt?.toEpochMilliseconds()?.toDouble()
}

private fun ImportUndoState.keptNames(isRemoved: Boolean): Array<String> =
    progress
        ?.keptGames
        .orEmpty()
        .filter { (it.status == null) == isRemoved }
        .mapNotNull { it.game?.name }
        .toTypedArray()

/**
 * What the import page shows. The text values are the names of the shared enums, and statuses are the server's. The
 * page's TypeScript types say which values each one has.
 */
@JsExport
class ImportView internal constructor(
    state: ImportState,
) {
    val gate: String? = state.gate?.name
    val step: String = state.step.name
    val platform: String? = state.platform?.name
    val popular: Array<GameCard>? = state.popular?.toCards()
    val popularFailed: Boolean = state.popularFailed
    val popularOfAll: Boolean = state.popularOfAll
    val picks: Array<GameCard> = state.picks.toCards()

    /** Games known to be in the collection, which cannot be picked, and on the wishlist. */
    val owned: IntArray = state.standings.ids { it is GameStanding.InCollection }
    val wishlisted: IntArray = state.standings.ids { it == GameStanding.OnWishlist }
    val status: String? = state.status?.apiName
    val rows: Array<ImportRowView> =
        state.rows
            .map { row ->
                val imported = row.imported?.let(::ImportedGameView)
                ImportRowView(row.game.toCard(), row.status?.apiName, row.kind.name, row.leavesWishlist, imported)
            }.toTypedArray()
    val checking: Boolean = state.checking

    /** The library could not be asked about some of the games, so it is not known which of them are in it. */
    val unchecked: Boolean = !state.checking && state.rows.any { it.game.id !in state.standings }
    val held: Int = state.held
    val newGames: Int = state.newGames
    val overBy: Int = state.overBy
    val collectionAudience: String = state.collectionAudience.name
    val wishlistAudience: String = state.wishlistAudience.name
    val total: Int = state.total
    val saved: Int = state.saved
    val imported: Int = state.imported
    val places: Array<ImportPlaceView> = state.places.map { ImportPlaceView(it.status, it.games) }.toTypedArray()
    val unchanged: Int = state.unchanged
    val foundAgain: Int = state.foundAgain
    val already: Int = state.already
    val failed: Array<ImportFailedView> =
        state.failed.map { ImportFailedView(it.game.toCard(), it.code) }.toTypedArray()
    val unsure: Array<GameCard> = state.unsure.toCards()

    /** How many games may or may not be in, which is told also while they are hidden. */
    val unsureCount: Int = state.unsureCount
    val notImported: Int = state.notImported
    val stop: String? = state.stop?.name

    /** When the day's limit allows the rest, in milliseconds since 1970. */
    val retryAt: Double? = state.retryAt?.toEpochMilliseconds()?.toDouble()

    /** Grows when the draft is replaced, so that the page lets go of the file or text it keeps. */
    val draft: Int = state.draft
    val canMatch: Boolean = state.canMatch
    val looking: Boolean = state.looking
    val waiting: Boolean = state.waiting
    val asked: Int = state.asked
    val asks: Int = state.asks
    val questions: Array<ImportQuestionView> = state.questions.map(::ImportQuestionView).toTypedArray()
    val repeated: Int = state.repeated
    val updated: Int = state.updated
    val replacing: Boolean = state.replacing
    val recent: Array<RecentImportView> = state.recent.map(::RecentImportView).toTypedArray()
    val result: RecentImportView? = state.result?.let(::RecentImportView)
    val undo: ImportUndoView? = state.undo?.let(::ImportUndoView)
}

private fun List<GameCardModel>.toCards(): Array<GameCard> = map(GameCardModel::toCard).toTypedArray()

private fun Map<Int, GameStanding>.ids(matches: (GameStanding) -> Boolean): IntArray =
    filterValues(matches).keys.toIntArray()
