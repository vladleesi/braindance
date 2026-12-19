// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import dev.vladleesi.braindanceapp.data.library.GameRelease
import dev.vladleesi.braindanceapp.data.library.GameState
import dev.vladleesi.braindanceapp.data.library.LibraryEntry
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryGame
import dev.vladleesi.braindanceapp.data.library.LibraryList
import dev.vladleesi.braindanceapp.data.library.LibraryOverview
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ListGame
import dev.vladleesi.braindanceapp.data.library.ListGamesPage
import dev.vladleesi.braindanceapp.data.library.ShelfItem
import dev.vladleesi.braindanceapp.data.library.ShelfPage
import dev.vladleesi.braindanceapp.data.library.field
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.toCoverUrl
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Instant

internal fun LibraryEntry.toFields(): EntryFields = EntryFields(rating, hours, platformId, startedOn, finishedOn, notes)

/** A change that sets [status] and the [fields] that are set. A removal cleared every other field already. */
internal fun entryChange(
    status: LibraryStatus,
    fields: EntryFields?,
): LibraryEntryChange =
    LibraryEntryChange(
        status = field(status.apiName),
        rating = fields?.rating?.let(::field),
        hours = fields?.hours?.let { JsonPrimitive(it) },
        platformId = fields?.platformId?.let { JsonPrimitive(it) },
        startedOn = fields?.startedOn?.let(::field),
        finishedOn = fields?.finishedOn?.let(::field),
        notes = fields?.notes?.let(::field),
    )

internal fun LibraryEntry.standing(): GameStanding = GameStanding.ofApiName(status)

internal fun GameState.record(): GameRecord = GameRecord(GameStanding.ofApiName(entry?.status), listIds.toSet())

internal fun LibraryOverview.toSummary(): LibrarySummary =
    LibrarySummary(
        counts =
            mapOf(
                LibraryStatus.Playing to collection.playing,
                LibraryStatus.Completed to collection.completed,
                LibraryStatus.Backlog to collection.backlog,
                LibraryStatus.Paused to collection.paused,
                LibraryStatus.Dropped to collection.dropped,
            ),
        collectionTotal = collection.total,
        wishlistCount = wishlist,
        lists =
            lists
                .filterNot { it.deleted }
                .map { list ->
                    ListSummary(
                        id = list.id,
                        name = list.name,
                        description = list.description,
                        gameCount = list.gameCount,
                        coverUrls = list.covers.mapNotNull { it.url?.toCoverUrl(CoverSize.P_720) },
                    )
                },
        caps = LibraryCaps(limits.games, limits.lists, limits.gamesPerList, limits.listGamesTotal),
    )

/** The list, or null when it is a tombstone. A live list without a name breaks the contract. */
internal fun LibraryList.toHeader(): ListHeader? {
    if (deleted) return null
    val liveName = name ?: throw LibraryContractException("A live list has no name")
    return ListHeader(id, liveName, description, gameCount)
}

internal fun ShelfPage.toPage(readSequence: Long): LibraryPage<ShelfEntry> =
    LibraryPage(items.map { it.toEntry(readSequence) }, total.toCount(), nextCursor)

private fun ShelfItem.toEntry(readSequence: Long): ShelfEntry =
    ShelfEntry(igdbGameId, GameStanding.ofApiName(status), game?.toFacts(), parseAddedAt(addedAt), readSequence)

/** The page of a list read. A tombstone means the list is gone: it throws [ListGoneException]. */
internal fun ListGamesPage.toResult(readSequence: Long): ListGamesResult {
    if (list?.deleted == true) throw ListGoneException()
    return ListGamesResult(
        header = list?.toHeader(),
        page = LibraryPage(items.map { it.toEntry(readSequence) }, total.toCount(), nextCursor),
    )
}

private fun ListGame.toEntry(readSequence: Long): ListEntry =
    ListEntry(
        igdbGameId,
        GameStanding.ofApiName(libraryStatus),
        game?.toFacts(),
        parseAddedAt(addedAt),
        readSequence,
    )

private fun Long.toCount(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

private fun LibraryGame.toFacts(): LibraryGameFacts =
    LibraryGameFacts(
        name = name,
        coverUrl = cover?.url?.toCoverUrl(CoverSize.P_720),
        release = release?.toDate(),
        adult = adult,
    )

/**
 * The release date, or null for a precision this app does not know. A date that is not one breaks the contract:
 * guessing one would show a wrong date.
 */
private fun GameRelease.toDate(): ReleaseDate? {
    val knownPrecision =
        when (precision) {
            "day" -> ReleasePrecision.Day
            "month" -> ReleasePrecision.Month
            "quarter" -> ReleasePrecision.Quarter
            "year" -> ReleasePrecision.Year
            else -> null
        } ?: return null
    val start = parseDay(date) ?: throw LibraryContractException("A release date is not a date")
    return ReleaseDate(start, knownPrecision)
}

/**
 * The moment of an `added_at` such as "2026-12-14T23:30:00.123456Z". The backend writes up to six fraction digits.
 * Text that is not a moment breaks the contract: guessing a date would show a wrong one.
 */
private fun parseAddedAt(text: String): Instant =
    try {
        Instant.parse(text)
    } catch (error: IllegalArgumentException) {
        throw LibraryContractException("An added date is not a date")
    }

/** The date of "2026-10-29", or null for anything else. Read by hand: the format parser is large for one shape. */
private fun parseDay(text: String): LocalDate? {
    val parts = text.split('-')
    if (parts.size != DATE_PARTS || parts[0].length != YEAR_DIGITS) return null
    val (year, month, day) = parts.map { it.toIntOrNull() ?: return null }
    return try {
        LocalDate(year, month, day)
    } catch (error: IllegalArgumentException) {
        null
    }
}

private const val DATE_PARTS = 3
private const val YEAR_DIGITS = 4
