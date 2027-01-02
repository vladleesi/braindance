// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.ImportRecord
import dev.vladleesi.braindanceapp.data.library.ImportRow
import dev.vladleesi.braindanceapp.data.library.ImportRowResult
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LibrarySummary
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import kotlinx.coroutines.CompletableDeferred
import kotlin.time.Instant

/** What one review read about the account: where the picks stand, its games, its room, and who sees them. */
internal class ImportReviewRead(
    var standings: Map<Int, GameStanding> = emptyMap(),
    summary: LibrarySummary? = null,
    audiences: Pair<ImportAudience, ImportAudience>? = null,
) {
    val held = summary?.let { it.collectionTotal + it.wishlistCount } ?: 0
    val cap = summary?.caps?.games
    val collectionAudience = audiences?.first ?: ImportAudience.Unknown
    val wishlistAudience = audiences?.second ?: ImportAudience.Unknown
}

/** What the player chose on the import page, and what a press of Import sent of it. It belongs to one account. */
internal class ImportDraft(
    val userId: String?,
) {
    var step = ImportStep.Platform
    var platform: ImportPlatform? = null
    val picks = LinkedHashMap<Int, GameCardModel>()
    var status: LibraryStatus? = null

    /** The platform and copy the player gave all picked games, if any. */
    var platformId: Int? = null
    var copy: OwnedCopy? = null

    /** The step the file or list page was opened from, where Back from it goes. */
    var openedFrom = ImportStep.Platform

    /** The page the file or list came from, and whether the page still holds it. */
    var entry = ImportStep.Paste
    var holdsText = false

    /** The server's name of a file or list import, or null for picked games. */
    var source: String? = null
    val imports = ImportedRows()

    /** The games of the file or list, as last joined for the review. */
    val imported = LinkedHashMap<Int, ImportedGame>()
    var replacing = false

    /** Games are being looked up, and with [waiting] behind other players' lists. */
    var looking = false
    var waiting = false

    /** The games the review and the run are about. */
    val games: Map<Int, GameCardModel>
        get() = if (source == null) picks else imported.mapValues { it.value.game }

    /** Whether there is anything the player would lose. */
    val hasChoices: Boolean get() = picks.isNotEmpty() || holdsText || imports.rows.isNotEmpty()

    /**
     * Makes the review one of [named], the server's name of a file or list, or of picked games with null. Choices made
     * for the games of another source are not about these, and only a file's own review may ask to write over games.
     */
    fun startFrom(named: String?) {
        if (named != source) changes.clear()
        source = named
        replacing = false
    }

    /** Ends the look-up, if one is on, and says why with [reason]. */
    fun stopLooking(reason: ImportStopReason?) {
        if (!looking) return
        looking = false
        waiting = false
        stop = reason
        // In the list of titles, what was being asked again shows as unanswered once more.
        if (step == ImportStep.Match) imports.giveUpAsking()
        stopped.complete(Unit)
    }

    /** What the last review read, or nothing while one is reading. */
    var review = ImportReviewRead()

    /** The games of the review with their own status, or null for one left out. */
    val changes = HashMap<Int, LibraryStatus?>()

    /** The games of the last press of Import, and how many the review left out as already owned. */
    var rows = emptyList<ImportRow>()
    var owned = 0
    var importId: String? = null
    var startedAt: String? = null

    /** Whether the server takes no more games for [importId]. */
    var spent = false
    var record: ImportRecord? = null

    /** An earlier id holds some of what was imported, so undoing the current one would not take back all of it. */
    var split = false
    var counted = false
    val results = LinkedHashMap<Int, ImportRowResult>()
    val uncertain = LinkedHashSet<Int>()

    /** The games whose answer was lost under an import ID that was replaced, and those of them already counted. */
    val lostEarlier = HashSet<Int>()
    val foundCounted = HashSet<Int>()

    /** The games a stop or a new import gave up, which no later press sends. */
    val givenUp = HashSet<Int>()

    /** The games of the batch that is on its way. */
    var sending = emptyList<Int>()

    /** Completes when the player stops the run. */
    var stopped = CompletableDeferred<Unit>()
    var stop: ImportStopReason? = null
    var retryAt: Instant? = null

    /** Games of [lostEarlier] that the server has since found in the library. */
    fun foundAgain(): List<Int> =
        lostEarlier.filter { results[it]?.let { row -> row.result == "unchanged" && row.status != null } == true }

    fun unanswered(): List<ImportRow> =
        rows.filter { it.igdbGameId.toInt().let { id -> id !in results && id !in givenUp } }

    /** The games given up before they were sent. A lost answer may still have saved the others. */
    fun notSent(): List<Int> = givenUp.filterNot { it in uncertain }

    /**
     * Under another ID the server cannot say whether it was this import that saved the lost games. Gives up those a
     * second send could change after the player decided otherwise: all of them in a run that writes over games, and
     * else those to move off the wishlist. Filling leaves any other game that is there as it is.
     */
    fun carryLostToNewId() {
        lostEarlier += uncertain
        for (row in rows) {
            val id = row.igdbGameId.toInt()
            if ((replacing || row.fromWishlist == true) && id in uncertain) givenUp += id
        }
    }

    fun giveUpTheRest() {
        givenUp += unanswered().map { it.igdbGameId.toInt() }
    }

    /** Whether the review could check where every one of its games stands. */
    fun isAllChecked() = games.keys.all { it in review.standings }

    /** Games of the library are written over only when the review could say which they are. */
    fun writesOver() = replacing && isAllChecked()

    /**
     * The games of the review, as Import would save them. While the library is asked again, [isWritingOver] is the
     * choice as made.
     */
    fun reviewRows(isWritingOver: Boolean): List<ImportReviewRow> {
        val inReview = games
        // A review that could not check every game asks for no move.
        val checkedAll = isAllChecked()
        return inReview.values.mapNotNull { game ->
            val joined = if (source == null) null else imported[game.id]
            val answer = joined?.status ?: status ?: return@mapNotNull null
            val changed = changes[game.id]
            val wanted = changed ?: answer
            val standing = review.standings[game.id]
            val onWishlist = standing == GameStanding.OnWishlist
            val kind =
                when {
                    game.id in changes && changed == null -> ImportRowKind.LeftOut
                    standing is GameStanding.InCollection -> ImportRowKind.Owned
                    onWishlist && wanted == LibraryStatus.Wishlist -> ImportRowKind.Owned
                    else -> ImportRowKind.Add
                }
            // A file written over a game in the collection gives it the status it names, and never Wishlist.
            val isWritten = isWritingOver && joined?.statusFromFile == true && answer != LibraryStatus.Wishlist
            ImportReviewRow(
                game = game,
                status =
                    when {
                        standing !is GameStanding.InCollection -> wanted
                        isWritten -> answer
                        else -> standing.status
                    },
                kind = kind,
                leavesWishlist = checkedAll && onWishlist && kind == ImportRowKind.Add,
                imported = joined,
            )
        }
    }

    /** How many games of [rows] the library does not hold yet. One on the wishlist is in it already. */
    fun newGames(rows: List<ImportReviewRow>): Int =
        rows.count { it.kind == ImportRowKind.Add && review.standings[it.game.id] != GameStanding.OnWishlist }

    fun overBy(rows: List<ImportReviewRow>): Int {
        val room = review.cap ?: return 0
        val new = newGames(rows)
        return if (new == 0) 0 else (review.held + new - room).coerceAtLeast(0)
    }

    fun toImportRow(row: ImportReviewRow): ImportRow? {
        val joined = row.imported
        val id = row.game.id
        if (joined != null) {
            // A row of a game in the collection offers no status, so one chosen before it got there is not sent.
            val changed = changes[id].takeUnless { review.standings[id] is GameStanding.InCollection }
            return joined.toImportRow(changed ?: joined.status, changed != null, row.leavesWishlist)
        }
        // Only a game already in the collection can be without a status, and no picked one of these is in it.
        val saved = row.status ?: return null
        // An answer of Wishlist says the player does not own the games, so none takes a platform or a copy.
        val isOwned = status != LibraryStatus.Wishlist
        return ImportRow(
            id.toLong(),
            saved.apiName,
            fromWishlist = true.takeIf { row.leavesWishlist },
            platformId = platformId.takeIf { isOwned },
            ownedCopy = copy.takeIf { isOwned },
        )
    }

    /**
     * The destinations of the games added or moved, as they were sent. An updated game keeps its status, so it has
     * none.
     */
    fun places(): List<ImportPlace> {
        val sentTo = rows.associate { it.igdbGameId to it.status }
        return results.values
            .filter { it.result == "added" || it.result == "moved" }
            .mapNotNull { sentTo[it.igdbGameId] }
            .groupBy { it }
            .map { (status, sent) -> ImportPlace(status, sent.size) }
    }
}

/**
 * The platform and copy that every picked game is saved with, or null for one not given. They stay with the draft,
 * and an answer of Wishlist sends neither. The rows of a file or list bring their own.
 */
fun ImportViewModel.setPlatformAndCopy(
    platformId: Int?,
    copy: OwnedCopy?,
) {
    draft.platformId = platformId
    draft.copy = copy
}
