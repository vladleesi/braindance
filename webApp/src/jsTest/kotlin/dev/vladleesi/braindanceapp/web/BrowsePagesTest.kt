// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.components.home.GameCardLabel
import dev.vladleesi.braindanceapp.ui.components.home.GameCardModel
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

private const val TOP_GAMES = """{"year":2026,"games":[{"id":1,"name":"A"}]}"""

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

    private val today get() =
        Clock.System
            .now()
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date

    @Test
    fun homeLoadsItsWeekOnceAndNeverTheDiscoverRoutes() =
        runFacadeTest {
            app { json("[]") }.openHome().alsoDisposeLater { dispose() }
            runCurrent()

            assertEquals(1, requestsTo("/v1/games/this-week"))
            assertEquals(0, requestsTo("/v1/games/top-of-year"))
            assertEquals(0, requestsTo("/v1/games/all-time"))
        }

    @Test
    fun discoverLoadsItsTwoRoutesOnceWithoutParametersAndNotTheWeek() =
        runFacadeTest {
            app { request ->
                if (request.url.encodedPath == "/v1/games/top-of-year") json(TOP_GAMES) else json("[]")
            }.openDiscover().alsoDisposeLater { dispose() }
            runCurrent()

            assertEquals(listOf("GET /v1/games/all-time"), requests.filter { "all-time" in it }, "no parameters")
            assertEquals(listOf("GET /v1/games/top-of-year"), requests.filter { "top-of-year" in it })
            assertEquals(2, requests.size, requests.joinToString())
        }

    @Test
    fun discoverNamesTheTopGamesYearOnlyOnceTheyHaveLoaded() =
        runFacadeTest {
            val screen =
                app { request ->
                    if (request.url.encodedPath == "/v1/games/top-of-year") json(TOP_GAMES) else json("[]")
                }.openDiscover().alsoDisposeLater { dispose() }
            assertNull(screen.state.get().topGamesYear, "no year while loading")
            runCurrent()

            val view = screen.state.get()
            assertEquals(2026, view.topGamesYear)
            assertEquals(listOf("A"), view.topOfYear.items.map { it.title })
            assertEquals(LoadStatus.Empty, view.allTime.status)
        }

    @Test
    fun aFailedTopGamesShelfHasNoYearAndLeavesAllTime() =
        runFacadeTest {
            val screen =
                app { request ->
                    when (request.url.encodedPath) {
                        "/v1/games/top-of-year" -> failure(HttpStatusCode.InternalServerError)
                        else -> json("""[{"id":4,"name":"Classic"}]""")
                    }
                }.openDiscover().alsoDisposeLater { dispose() }
            runCurrent()

            val view = screen.state.get()
            assertEquals(LoadStatus.Failed, view.topOfYear.status)
            assertNull(view.topGamesYear)
            assertEquals(listOf("Classic"), view.allTime.items.map { it.title })
        }

    @Test
    fun homeLabelsTheWeeksGamesFromKotlin() =
        runFacadeTest {
            val releaseSeconds = today.atStartOfDayIn(TimeZone.UTC).epochSeconds
            val screen =
                app { request ->
                    if (request.url.encodedPath == "/v1/games/this-week") {
                        json("""[{"id":7,"name":"Today game","first_release_date":$releaseSeconds}]""")
                    } else {
                        json("[]")
                    }
                }.openHome().alsoDisposeLater { dispose() }
            assertTrue(screen.state.get().showReleasingThisWeek, "it shows while it loads")
            runCurrent()

            val view = screen.state.get()
            assertTrue(view.showReleasingThisWeek)
            val card = view.releasingThisWeek.items.single()
            assertEquals(CardLabelKind.ReleasesToday, card.labelKind)
            assertNull(card.labelValue)
        }

    @Test
    fun anEmptyWeekLeavesItsShelfOut() =
        runFacadeTest {
            val screen = app { json("[]") }.openHome().alsoDisposeLater { dispose() }
            runCurrent()

            assertFalse(screen.state.get().showReleasingThisWeek, "an empty week leaves the shelf out")
        }

    @Test
    fun aFailedWeekStaysForTryAgain() =
        runFacadeTest {
            val screen =
                app { request ->
                    if (request.url.encodedPath == "/v1/games/this-week") failure() else json("[]")
                }.openHome().alsoDisposeLater { dispose() }
            runCurrent()

            val view = screen.state.get()
            assertTrue(view.showReleasingThisWeek)
            assertEquals(LoadStatus.Failed, view.releasingThisWeek.status)
        }

    @Test
    fun aWeekdayLabelCarriesItsDayAsAnUpperCaseName() {
        val card = GameCard(GameCardModel(1, "G", "", GameCardLabel.ReleasesOn(DayOfWeek.FRIDAY)))

        assertEquals(CardLabelKind.ReleasesOn, card.labelKind)
        assertEquals("FRIDAY", card.labelValue)
        val tomorrow = GameCard(GameCardModel(2, "G", "", GameCardLabel.ReleasesTomorrow))
        assertEquals(CardLabelKind.ReleasesTomorrow, tomorrow.labelKind)
    }

    @Test
    fun popularOfAllTimeOpensAsAListThatPages() =
        runFacadeTest {
            val firstPage = (1..20).joinToString(",", "[", "]") { """{"id":$it,"name":"Game $it"}""" }
            val screen =
                app { request ->
                    when (request.url.parameters["page"]) {
                        null -> json(firstPage)
                        else -> json("""[{"id":99,"name":"Last"}]""")
                    }
                }.openList(ListKind.AllTime).alsoDisposeLater { dispose() }
            runCurrent()

            assertEquals(ListKind.AllTime, screen.state.get().kind)
            assertEquals(
                20,
                screen.state
                    .get()
                    .games.size,
            )
            assertEquals("$TEST_WEB/all-time", screen.state.get().shareUrl)
            assertEquals(MoreKind.Available, screen.state.get().more)

            screen.loadMore()
            runCurrent()

            assertEquals(
                21,
                screen.state
                    .get()
                    .games.size,
            )
            assertEquals(MoreKind.None, screen.state.get().more)
            assertEquals(listOf("GET /v1/games/all-time", "GET /v1/games/all-time?page=2"), requests)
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
    fun aCardsCoverOffersCompactPhonesOnlyTheTwoSmallerSizes() {
        val cover = "https://images.igdb.com/igdb/image/upload/t_720p/c3.jpg"
        val image = GameCard(GameCardModel(3, "G", cover)).image

        assertEquals(
            "https://images.igdb.com/igdb/image/upload/t_cover_small_2x/c3.jpg 180w, " +
                "https://images.igdb.com/igdb/image/upload/t_cover_big/c3.jpg 264w",
            image?.compactSrcSet,
        )
        assertEquals("${image?.compactSrcSet}, $cover 540w", image?.srcSet)
        assertNull(GameCard(GameCardModel(4, "G", "")).image)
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
            assertNull(coverSources(sample)?.compactSrcSet)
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
