// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryProblem
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.RecentImport
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import kotlin.time.Instant

/** Where the player's games are. [popular] is the server's name of the list of popular games shown there. */
enum class ImportPlatform(
    internal val popular: String?,
) {
    Steam("pc"),
    PlayStation("playstation"),
    Xbox("xbox"),
    Switch("switch"),
    Epic("pc"),
    Gog("pc"),
    Elsewhere(null),
}

/** [File], [Paste] and [Questions] are read by the page, which keeps the file or the text. */
enum class ImportStep { Platform, File, Paste, Questions, LookingUp, Match, Pick, Where, Review, Saving, Stopped, Done }

/** Why the import itself cannot show. */
enum class ImportGate {
    /** The stored session is not read yet. */
    Loading,
    Guest,

    /** The session ended while games were picked. They come back when the same account signs in. */
    SignedOut,
    Closed,
}

/** Why a run stopped before every game had an answer. Only looking games up is stopped by the [Player]. */
enum class ImportStopReason { Connection, DailyLimit, Off, NewImport, SignedOut, Player, Other }

/** Who can see the games of one shelf on the player's profile. */
enum class ImportAudience { OnlyYou, Everyone, Unknown }

/** What the review does with a picked game. */
enum class ImportRowKind { Add, Owned, LeftOut }

/** [status] is null for a game in the collection under a status this app does not know. */
class ImportReviewRow(
    val game: GameCardModel,
    val status: LibraryStatus?,
    val kind: ImportRowKind,
    val leavesWishlist: Boolean,
    /** What the file or list says about the game, or null for a picked one. */
    val imported: ImportedGame? = null,
)

/** A picked game that did not get in: [code] is the server's reason, and null means it can be tried again. */
class ImportFailedRow(
    val game: GameCardModel,
    val code: String?,
)

/** Where [games] of the added and moved games were sent: [status], the server's name. */
data class ImportPlace(
    val status: String,
    val games: Int,
)

/**
 * Everything the import page shows. A guest and an ended session get nothing of the picks but the counts. [total],
 * [saved], [imported] and [unsure] are about the games sent by the last press.
 */
data class ImportState(
    val gate: ImportGate?,
    val step: ImportStep,
    val platform: ImportPlatform?,
    /** Popular games of the platform, or null while they load or after they failed to ([popularFailed]). */
    val popular: List<GameCardModel>?,
    val popularFailed: Boolean,
    /** Whether [popular] is the list of all time, shown because the platform's did not come. */
    val popularOfAll: Boolean,
    val picks: List<GameCardModel>,
    /** Where each game stands that has been looked up, in Review by that review. A game missing may be anywhere. */
    val standings: Map<Int, GameStanding>,
    val status: LibraryStatus?,
    val rows: List<ImportReviewRow>,
    /** The review is reading the library and the profile, so it cannot be imported yet. */
    val checking: Boolean,
    /** How many games the library holds, how many it would gain, and how many more than its cap that is. */
    val held: Int,
    val newGames: Int,
    val overBy: Int,
    val collectionAudience: ImportAudience,
    val wishlistAudience: ImportAudience,
    val total: Int,
    /** Games the server answered for, whatever it said. */
    val saved: Int,
    /** Games the server added, moved or updated. */
    val imported: Int,
    /** Where the added and moved games were sent. */
    val places: List<ImportPlace>,
    /** Games the server answered were in the library already, apart from those of [foundAgain]. */
    val unchanged: Int,
    /** Games in the library that this import may have added: the first answer was lost, and nobody can tell. */
    val foundAgain: Int,
    /** Games already in the library, found by the review or by the server. */
    val already: Int,
    val failed: List<ImportFailedRow>,
    /** Games whose answer was lost, so they may or may not be in the library. */
    val unsure: List<GameCardModel>,
    val unsureCount: Int,
    /** Games the player stopped before they were saved. */
    val notImported: Int,
    val stop: ImportStopReason?,
    /** When the day's limit allows the rest. */
    val retryAt: Instant?,
    /** Grows when the draft is replaced, so that the page lets go of the file or list it keeps. */
    val draft: Int,
    /** Whether the server can find the games of a list. */
    val canMatch: Boolean,
    /** Games are being looked up, and with [waiting] the server is busy with other players' lists. */
    val looking: Boolean,
    val waiting: Boolean,
    /** How many of the [asks] of the rows have an answer. */
    val asked: Int,
    val asks: Int,
    /** The titles the player has to choose a game for, or already chose one for. */
    val questions: List<ImportQuestion>,
    /** Rows that only repeat another one. */
    val repeated: Int,
    /** Games already in the library that take what the file says. */
    val replacing: Boolean,
    /** Games already in the library that the server changed. */
    val updated: Int,
    /** The imports the account made lately, newest first. */
    val recent: List<RecentImport>,
    /** The one of [recent] that the result on screen stands for, when it can be undone whole. */
    val result: RecentImport?,
    val undo: ImportUndoState?,
)

/** Why a failed call stops the import. */
internal fun LibraryProblem.toStopReason(): ImportStopReason =
    when (this) {
        LibraryProblem.Network -> ImportStopReason.Connection
        LibraryProblem.SessionEnded -> ImportStopReason.SignedOut
        is LibraryProblem.NotFound -> ImportStopReason.Off
        else -> ImportStopReason.Other
    }
