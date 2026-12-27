// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.ListEntry
import dev.vladleesi.braindanceapp.data.library.ListGamesResult
import dev.vladleesi.braindanceapp.data.library.ListHeader
import dev.vladleesi.braindanceapp.data.library.ShelfEntry
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.ui.account.offset
import dev.vladleesi.braindanceapp.utils.dayIn
import dev.vladleesi.braindanceapp.utils.formatDateOmittingThisYear
import dev.vladleesi.braindanceapp.utils.formatShortDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

private const val LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_DAY = 86_400_000L

private val MonthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** A zone with a fixed offset, never a named one: Kotlin/JS has no time zone database. */
private class Zone(
    val label: String,
    val zone: TimeZone,
    val offsetMinutes: Int,
)

private val Zones =
    listOf(
        Zone("UTC", TimeZone.UTC, 0),
        Zone("UTC-12", offset(-12), -12 * 60),
        Zone("UTC+14", offset(14), 14 * 60),
        Zone("UTC+5:30", offset(5, 30), 5 * 60 + 30),
        Zone("UTC+5:45", offset(5, 45), 5 * 60 + 45),
    )

// Each instant sits on one side of a day or year boundary of some zone above. The server writes six fraction digits.
private val AddedAts =
    listOf(
        Instant.parse("2026-12-31T23:30:00.123456Z"),
        Instant.parse("2027-01-01T00:30:00Z"),
        Instant.parse("2026-12-31T10:00:00Z"), // 00:00 on January 1 at UTC+14
        Instant.parse("2026-12-31T09:59:59.999999Z"), // the second before
        Instant.parse("2027-01-01T12:00:00Z"), // 00:00 on January 1 at UTC-12
        Instant.parse("2027-01-01T11:59:59Z"), // the second before: December 31 at UTC-12
        Instant.parse("2026-12-31T18:30:00Z"), // 00:00 on January 1 at UTC+5:30
        Instant.parse("2026-12-31T18:29:59Z"),
        Instant.parse("2026-12-31T18:15:00Z"), // 00:00 on January 1 at UTC+5:45
        Instant.parse("2026-12-31T18:14:59Z"),
        Instant.parse("2026-06-15T12:00:00.5Z"),
    )

// Noon UTC on the last day of 2026: December 31 in every zone but UTC+14, where it is already 2027.
private val LastNoonOf2026 = Instant.parse("2026-12-31T12:00:00Z")

/** The day [moment] is at [offsetMinutes] from UTC, by arithmetic on the epoch, not by the library under test. */
private fun expectedDay(
    moment: Instant,
    offsetMinutes: Int,
): LocalDate {
    val local = moment.toEpochMilliseconds() + offsetMinutes * MILLIS_PER_MINUTE
    return LocalDate.fromEpochDays(local.floorDiv(MILLIS_PER_DAY).toInt())
}

/** "Dec 31" in the year of [today], "Jan 1, 2027" in another, spelled out here and not by the formatter. */
private fun expectedShort(
    day: LocalDate,
    today: LocalDate,
): String {
    val monthAndDay = "${MonthNames[day.month.ordinal]} ${day.day}"
    return if (day.year == today.year) monthAndDay else "$monthAndDay, ${day.year}"
}

/** The added dates in zones that decide where a day and a year start, each one injected and never the machine's. */
@OptIn(ExperimentalCoroutinesApi::class)
class AddedDateZonesTest : ViewModelTest() {
    @Test
    fun theDayAndBothFormatsAreRightAtEveryBoundaryOfEveryZone() {
        for (entry in Zones) {
            val today = expectedDay(LastNoonOf2026, entry.offsetMinutes)
            assertEquals(today, LastNoonOf2026.dayIn(entry.zone), "today at ${entry.label}")
            for (addedAt in AddedAts) {
                val label = "$addedAt at ${entry.label}"
                val day = expectedDay(addedAt, entry.offsetMinutes)
                assertEquals(day, addedAt.dayIn(entry.zone), label)
                assertEquals(expectedShort(day, today), day.formatDateOmittingThisYear(today), "short, $label")
                assertEquals(
                    "${MonthNames[day.month.ordinal]} ${day.day}, ${day.year}",
                    day.formatShortDate(),
                    "long, $label",
                )
            }
        }
    }

    @Test
    fun theZoneChangesTheYearRuleAtTheTurnOfTheYear() {
        // 2026-12-31T23:30 UTC is still 2026 at UTC and UTC-12, and 2027 at UTC+14, UTC+5:30 and UTC+5:45.
        val addedAt = Instant.parse("2026-12-31T23:30:00Z")
        val shown =
            Zones.associate {
                it.label to
                    addedAt
                        .dayIn(
                            it.zone,
                        ).formatDateOmittingThisYear(LastNoonOf2026.dayIn(it.zone))
            }
        assertEquals(
            mapOf(
                "UTC" to "Dec 31",
                "UTC-12" to "Dec 31",
                "UTC+14" to "Jan 1",
                "UTC+5:30" to "Jan 1, 2027",
                "UTC+5:45" to "Jan 1, 2027",
            ),
            shown,
        )
    }

    @Test
    fun aShelfRowSaysTheDayInTheZoneItIsGiven() =
        runTest(dispatcher) {
            for (entry in Zones) {
                val repository = FakeLibraryRepository()
                repository.shelfPage = {
                    val rows =
                        AddedAts.mapIndexed {
                            index,
                            moment,
                            ->
                            ShelfEntry(index + 1L, GameStanding.OnWishlist, null, moment, readSequence = 0)
                        }
                    LibraryRead.Value(LibraryPage(rows, rows.size, null))
                }
                val library = LibraryViewModel(LibrarySection.Wishlist, repository) { entry.zone }
                library.load()
                advanceUntilIdle()
                val shown =
                    library.state.value.pager
                        ?.items
                        .orEmpty()
                        .map { it.addedOn }
                assertEquals(AddedAts.map { expectedDay(it, entry.offsetMinutes) }, shown, entry.label)
            }
        }

    @Test
    fun aListRowSaysTheDayInTheZoneItIsGiven() =
        runTest(dispatcher) {
            for (entry in Zones) {
                val repository = FakeLibraryRepository()
                repository.listPage = {
                    val rows =
                        AddedAts.mapIndexed {
                            index,
                            moment,
                            ->
                            ListEntry(index + 1L, GameStanding.NotInLibrary, null, moment, readSequence = 0)
                        }
                    LibraryRead.Value(
                        ListGamesResult(ListHeader(LIST, "Co-op", null, rows.size), LibraryPage(rows, rows.size, null)),
                    )
                }
                val list = LibraryListViewModel(LIST, repository) { entry.zone }
                list.load()
                advanceUntilIdle()
                val shown =
                    list.state.value.pager.items
                        .map { it.addedOn }
                assertEquals(AddedAts.map { expectedDay(it, entry.offsetMinutes) }, shown, entry.label)
            }
        }
}
