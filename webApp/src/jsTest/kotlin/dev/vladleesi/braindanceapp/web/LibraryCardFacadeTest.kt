// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.data.repository.ReleaseDate
import dev.vladleesi.braindanceapp.data.repository.ReleasePrecision
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerMore
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerPhase
import dev.vladleesi.braindanceapp.ui.viewmodels.PagerState
import dev.vladleesi.braindanceapp.utils.formatDateOmittingThisYear
import dev.vladleesi.braindanceapp.utils.formatShortDate
import kotlinx.datetime.LocalDate
import kotlin.js.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a library card exports to the web: the added date in both lengths and the release year. */
internal class LibraryCardFacadeTest {
    private val addedOn = LocalDate(2026, 12, 15)
    private val today = LocalDate(2026, 12, 16)

    private fun item(
        release: ReleaseDate? = ReleaseDate(LocalDate(2027, 3, 5), ReleasePrecision.Day),
        addedOn: LocalDate? = this.addedOn,
        facts: Boolean = true,
    ) = LibraryItem(
        gameId = 7,
        standing = GameStanding.InCollection(LibraryStatus.Playing),
        facts = if (facts) LibraryGameFacts("Zelda", coverUrl = null, release = release, adult = false) else null,
        addedOn = addedOn,
    )

    @Test
    fun aCardExportsTheLongDateTheShortDateAndTheReleaseYear() {
        val card = LibraryCard(item(), today)
        assertEquals("Dec 15, 2026", card.addedText)
        assertEquals("Dec 15", card.addedShortText, "the short date has no year in the year of today")
        assertEquals(2027, card.releaseYear)
    }

    @Test
    fun theShortDateKeepsItsYearInAnotherYearThanToday() {
        val card = LibraryCard(item(), today = LocalDate(2027, 1, 2))
        assertEquals("Dec 15, 2026", card.addedText)
        assertEquals("Dec 15, 2026", card.addedShortText)
        assertEquals("Jan 1, 2027", LibraryCard(item(addedOn = LocalDate(2027, 1, 1)), today).addedShortText)
    }

    @Test
    fun aRowWithNoDateExportsNoneAndNoDateIsNeverMadeUp() {
        val card = LibraryCard(item(addedOn = null), today)
        assertNull(card.addedText)
        assertNull(card.addedShortText)
    }

    @Test
    fun theReleaseYearIsTheYearOfAnyPrecisionAndNothingForNoDateOrNoGame() {
        assertEquals(
            2026,
            LibraryCard(item(ReleaseDate(LocalDate(2026, 10, 1), ReleasePrecision.Quarter)), today).releaseYear,
        )
        assertEquals(
            2028,
            LibraryCard(item(ReleaseDate(LocalDate(2028, 1, 1), ReleasePrecision.Year)), today).releaseYear,
        )
        assertNull(LibraryCard(item(release = null), today).releaseYear, "to be announced")
        assertNull(LibraryCard(item(facts = false), today).releaseYear, "a game IGDB no longer knows")
    }

    @Test
    fun aResultsPageGivesEveryCardTheSameToday() {
        val state =
            PagerState(
                sort = LibrarySort.Added,
                searchText = "",
                query = null,
                phase = PagerPhase.Ready,
                items = listOf(item(), item(addedOn = LocalDate(2025, 12, 15))),
                total = 2,
                more = PagerMore.None,
                reloading = false,
                reloadFailed = false,
            )
        val cards = LibraryResults(state, today).cards
        assertEquals(listOf("Dec 15", "Dec 15, 2025"), cards.map { it.addedShortText })
    }

    @Test
    fun aResultsPageWithoutATodayUsesTheBrowsersDay() {
        val browser = Date()
        val today = LocalDate(browser.getFullYear(), browser.getMonth() + 1, browser.getDate())
        val state =
            PagerState(
                sort = LibrarySort.Added,
                searchText = "",
                query = null,
                phase = PagerPhase.Ready,
                items = listOf(item(addedOn = today), item(addedOn = LocalDate(today.year - 1, today.month, 1))),
                total = 2,
                more = PagerMore.None,
                reloading = false,
                reloadFailed = false,
            )
        val shown = LibraryResults(state).cards.map { it.addedShortText }
        // The day of today has no year, and the first of the month a year ago has its own.
        assertEquals(today.formatDateOmittingThisYear(today), shown.first())
        assertEquals(LocalDate(today.year - 1, today.month, 1).formatShortDate(), shown.last())
    }
}
