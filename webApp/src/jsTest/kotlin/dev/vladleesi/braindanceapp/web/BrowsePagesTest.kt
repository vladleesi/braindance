// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the browse pages read besides the screens' lists: the events list's link and the Releases week. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class BrowsePagesTest : FacadeTest() {
    @Test
    fun theEventsListCarriesItsPublicLink() =
        runFacadeTest {
            val screen = app { json("[]") }.openEvents().alsoDisposeLater { dispose() }
            runCurrent()

            assertEquals(LoadStatus.Empty, screen.state.get().phase)
            assertEquals("$TEST_WEB/events", screen.state.get().shareUrl)
        }

    @Test
    fun theEventsListHasNoLinkWithoutAPublicOrigin() =
        runFacadeTest {
            val screen =
                app(config = testConfig(webOrigin = "")) { failure() }.openEvents().alsoDisposeLater { dispose() }
            runCurrent()

            assertEquals(LoadStatus.Failed, screen.state.get().phase)
            assertNull(screen.state.get().shareUrl)
        }

    @Test
    fun theWeekStartsOnMondayAndMarksToday() {
        val week = releaseWeek(LocalDate(2026, 12, 8), PlainNames)

        assertEquals(listOf(7, 8, 9, 10, 11, 12, 13), week.days.map { it.dayOfMonth })
        assertEquals(listOf(8), week.days.filter { it.today }.map { it.dayOfMonth })
        assertEquals("2026-12", week.month)
        assertEquals("2026-12-07 short", week.days.first().weekday)
        assertEquals("2026-12-07 narrow", week.days.first().narrowWeekday)
    }

    @Test
    fun aWeekRunsAcrossTheEndOfAMonthAndAYear() {
        val week = releaseWeek(LocalDate(2026, 12, 31), PlainNames)

        assertEquals(listOf(28, 29, 30, 31, 1, 2, 3), week.days.map { it.dayOfMonth })
        assertEquals("2026-12", week.month)
        assertTrue(week.days[3].today)
    }

    @Test
    fun onSundayTheWeekIsTheOneEndingToday() {
        val week = releaseWeek(LocalDate(2026, 12, 13), PlainNames)

        assertEquals(listOf(7, 8, 9, 10, 11, 12, 13), week.days.map { it.dayOfMonth })
        assertTrue(week.days.last().today)
    }

    @Test
    fun theBrowserNamesTheMonthAndTheDays() {
        val week = releaseWeek(LocalDate(2026, 12, 8))

        assertTrue(week.month.contains("2026"), week.month)
        assertTrue(week.days.all { it.weekday.isNotBlank() && it.narrowWeekday.isNotBlank() })
        assertEquals(
            7,
            week.days
                .map { it.weekday }
                .toSet()
                .size,
        )
    }

    @Test
    fun aFixtureBuildDrawsSampleImagesAndNoOtherBuildDoes() {
        val sample = "https://fixtures.invalid/igdb/image/upload/t_720p/cover-102.webp"
        try {
            FixtureImages.configure("https://fixtures.invalid/")
            val drawn = FixtureImages.dataUrlOrNull(sample)
            assertTrue(drawn?.startsWith("data:image/svg+xml,") == true, drawn)
            assertEquals(drawn, coverSources(sample)?.src)
            assertNull(coverSources(sample)?.srcSet)
            assertNull(FixtureImages.dataUrlOrNull("https://images.igdb.com/igdb/image/upload/t_720p/cover-102.webp"))
            assertNull(FixtureImages.dataUrlOrNull("https://fixtures.invalid.example.com/cover-102.webp"))

            FixtureImages.configure(TEST_API)
            assertNull(FixtureImages.dataUrlOrNull(sample))
            assertEquals(sample, coverSources(sample)?.src)
        } finally {
            FixtureImages.configure(TEST_API)
        }
    }

    private object PlainNames : CalendarNames {
        override fun month(date: LocalDate): String = "${date.year}-${date.month.number}"

        override fun weekday(
            date: LocalDate,
            narrow: Boolean,
        ): String = "$date ${if (narrow) "narrow" else "short"}"
    }
}
