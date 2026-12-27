// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.ui.library.toItem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The stamps that say from which point a read of a date is current, and the rows that follow them. */
class DatesCurrentFromTest {
    private val added = Instant.parse("2026-12-14T12:00:00Z")
    private val day = LocalDate(2026, 12, 14)

    private fun shelfRow(readSequence: Long) = ShelfEntry(7, GameStanding.OnWishlist, null, added, readSequence)

    private fun listRow(readSequence: Long) = ListEntry(7, GameStanding.OnWishlist, null, added, readSequence)

    @Test
    fun aKeyThatWasNeverStampedIsCurrentFromTheStart() {
        val dates = DatesCurrentFrom.Empty
        assertEquals(0L, dates.entry(7))
        assertEquals(0L, dates.listItem("a", 7))
    }

    @Test
    fun aRowShowsItsDateFromTheStampOnAndHidesItBefore() {
        val dates = DatesCurrentFrom(entries = mapOf(7L to 5L), listItems = mapOf("a" to mapOf(7L to 5L)))
        for ((readSequence, shown) in mapOf(4L to false, 5L to true, 6L to true)) {
            assertEquals(
                if (shown) day else null,
                shelfRow(readSequence).toItem(GameStanding.OnWishlist, TimeZone.UTC, dates).addedOn,
                "a shelf row read at $readSequence",
            )
            assertEquals(
                if (shown) day else null,
                listRow(readSequence).toItem(GameStanding.OnWishlist, "a", TimeZone.UTC, dates).addedOn,
                "a list row read at $readSequence",
            )
        }
    }

    @Test
    fun aRowOfAnotherListOrAnotherGameKeepsItsDate() {
        val dates = DatesCurrentFrom(entries = mapOf(8L to 9L), listItems = mapOf("a" to mapOf(8L to 9L)))
        assertEquals(day, shelfRow(1).toItem(GameStanding.OnWishlist, TimeZone.UTC, dates).addedOn)
        assertEquals(day, listRow(1).toItem(GameStanding.OnWishlist, "a", TimeZone.UTC, dates).addedOn)
        val onAnotherList = DatesCurrentFrom(listItems = mapOf("b" to mapOf(7L to 9L)))
        assertEquals(day, listRow(1).toItem(GameStanding.OnWishlist, "a", TimeZone.UTC, onAnotherList).addedOn)
    }

    @Test
    fun aChangeOnItsWayHidesEveryReadWhateverItsPosition() {
        val dates = DatesCurrentFrom(entries = mapOf(7L to DatesCurrentFrom.ON_ITS_WAY))
        assertEquals(null, shelfRow(Long.MAX_VALUE - 1).toItem(GameStanding.OnWishlist, TimeZone.UTC, dates).addedOn)
    }

    @Test
    fun aStampMovesTheSequenceOnAndNeverLowersAKey() {
        val first = DatesCurrentFrom(sequence = 3).stamped(setOf(7L), setOf(ListGameKey("a", 7)))
        assertEquals(4L, first.sequence)
        assertEquals(4L, first.entry(7))
        assertEquals(4L, first.listItem("a", 7))

        val raised = first.copy(entries = mapOf(7L to 10L))
        val again = raised.stamped(setOf(7L), emptySet())
        assertEquals(5L, again.sequence)
        assertEquals(10L, again.entry(7), "a key that is already later is kept")
        assertEquals(4L, again.listItem("a", 7), "and a key that is not named is not moved")
    }

    @Test
    fun aReplacedDatabaseMakesEveryEarlierReadOutdatedAndKeepsNoKey() {
        val before = DatesCurrentFrom(sequence = 4).stamped(setOf(7L), emptySet())
        val after = before.afterReplacedDatabase()
        assertEquals(emptyMap(), after.entries)
        assertEquals(6L, after.floor)
        assertEquals(6L, after.sequence)
        assertEquals(6L, after.entry(99), "every game, also one that was never stamped")
        assertEquals(6L, after.listItem("a", 99))
        assertEquals(null, shelfRow(5).toItem(GameStanding.OnWishlist, TimeZone.UTC, after).addedOn)
        assertEquals(day, shelfRow(6).toItem(GameStanding.OnWishlist, TimeZone.UTC, after).addedOn)
    }
}
