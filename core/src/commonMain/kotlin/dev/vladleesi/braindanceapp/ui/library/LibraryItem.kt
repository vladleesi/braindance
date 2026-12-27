// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.DatesCurrentFrom
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.library.ListEntry
import dev.vladleesi.braindanceapp.data.library.ShelfEntry
import dev.vladleesi.braindanceapp.utils.dayIn
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** A game on a library page: where it stands now, which changes at once when the player changes it. */
data class LibraryItem(
    val gameId: Long,
    val standing: GameStanding,
    /** Null when IGDB no longer knows the game. */
    val facts: LibraryGameFacts?,
    /**
     * The day the game was added, in the device's time zone, as the page was read. Null for a row whose date the server
     * has replaced since the page was read, or is replacing: the next read has the new one.
     */
    val addedOn: LocalDate?,
)

/**
 * The shelf row as the player sees it now, with [standing] from the library's memory. It keeps the read's date while
 * the repository counts no change that dates the game again after the read started: a change of side (collection,
 * wishlist, none), a removal, or a return. [dates] says from which point a read of this game is current, so the row
 * keeps nothing of its own, and writes merged into one emission are still seen.
 */
internal fun ShelfEntry.toItem(
    standing: GameStanding,
    zone: TimeZone,
    dates: DatesCurrentFrom,
): LibraryItem {
    val current = readSequence >= dates.entry(gameId)
    return LibraryItem(gameId, standing, facts, addedOn = if (current) addedAt.dayIn(zone) else null)
}

/**
 * The list row as the player sees it now. A list keeps its own date whatever happens to the game's library entry: only
 * a change of this game's membership of this list moves it ([DatesCurrentFrom.listItem]).
 */
internal fun ListEntry.toItem(
    standing: GameStanding,
    listId: String,
    zone: TimeZone,
    dates: DatesCurrentFrom,
): LibraryItem {
    val current = readSequence >= dates.listItem(listId, gameId)
    return LibraryItem(gameId, standing, facts, addedOn = if (current) addedAt.dayIn(zone) else null)
}
