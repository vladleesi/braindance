// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.library.ImportState
import kotlin.js.JsExport

/** A game of the review: [kind] is `Add`, `Owned` or `LeftOut`. */
@JsExport
class ImportRowView internal constructor(
    val game: GameCard,
    val status: String?,
    val kind: String,
    val leavesWishlist: Boolean,
)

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
            .map { ImportRowView(it.game.toCard(), it.status?.apiName, it.kind.name, it.leavesWishlist) }
            .toTypedArray()
    val checking: Boolean = state.checking

    /** The library could not be asked about some of the picks, so it is not known which of them are in it. */
    val unchecked: Boolean = !state.checking && state.picks.any { it.id !in state.standings }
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
}

private fun List<GameCardModel>.toCards(): Array<GameCard> = map(GameCardModel::toCard).toTypedArray()

private fun Map<Int, GameStanding>.ids(matches: (GameStanding) -> Boolean): IntArray =
    filterValues(matches).keys.toIntArray()
