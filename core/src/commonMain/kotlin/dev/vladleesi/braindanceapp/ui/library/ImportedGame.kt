// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.ImportRow
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.ui.common.GameCardModel

/**
 * One game of a list or file with what its rows say together, joined from [plays] rows. [notesLeftOut] and
 * [datesDropped] say that some of it did not fit.
 */
data class ImportedGame(
    val game: GameCardModel,
    val status: LibraryStatus,
    val statusFromFile: Boolean,
    val plays: Int,
    val verdict: String?,
    val hours: Double?,
    val platformId: Int?,
    val startedOn: String?,
    val finishedOn: String?,
    val notes: String?,
    val noteShortened: Boolean,
    val notesLeftOut: Boolean,
    val datesDropped: Boolean,
    val ownedCopy: OwnedCopy?,
    val allAchievements: Boolean,
) {
    /** Whether the rows bring anything a game in the library could take. */
    internal val bringsSomething: Boolean
        get() =
            statusFromFile ||
                allAchievements ||
                listOf(verdict, hours, platformId, startedOn, finishedOn, notes, ownedCopy).any { it != null }

    /** The row to save, under [status], which [isChanged] says the player chose in the review. */
    internal fun toImportRow(
        status: LibraryStatus,
        isChanged: Boolean,
        fromWishlist: Boolean,
    ): ImportRow =
        ImportRow(
            igdbGameId = game.id.toLong(),
            status = status.apiName,
            fromWishlist = true.takeIf { fromWishlist },
            rating = verdict,
            hours = hours,
            platformId = platformId,
            startedOn = startedOn,
            finishedOn = finishedOn,
            notes = notes,
            ownedCopy = ownedCopy,
            allAchievements = true.takeIf { allAchievements },
            keepStatus = true.takeIf { !statusFromFile && !isChanged },
        )
}
