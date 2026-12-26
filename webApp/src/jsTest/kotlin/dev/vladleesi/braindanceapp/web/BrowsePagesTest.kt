// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
    fun homeGroupsTheWeeksGamesByDayInKotlin() =
        runFacadeTest {
            val releaseSeconds = today.atStartOfDayIn(TimeZone.UTC).epochSeconds
            val laterSeconds = today.plus(3, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC).epochSeconds
            val todays =
                (1..6).joinToString(
                    ",",
                ) { """{"id":$it,"name":"Today $it","first_release_date":$releaseSeconds}""" }
            val screen =
                app { request ->
                    if (request.url.encodedPath == "/v1/games/this-week") {
                        json("""[$todays,{"id":7,"name":"Later","first_release_date":$laterSeconds}]""")
                    } else {
                        json("[]")
                    }
                }.openHome().alsoDisposeLater { dispose() }
            assertTrue(screen.state.get().showReleasingThisWeek, "it shows while it loads")
            runCurrent()

            val view = screen.state.get()
            assertTrue(view.showReleasingThisWeek)
            val days = view.releasingThisWeek.items
            assertEquals(listOf(today.toString(), today.plus(3, DateTimeUnit.DAY).toString()), days.map { it.date })
            assertEquals(listOf(0, 3), days.map { it.daysFromToday })
            assertEquals(listOf(listOf(1, 2, 3, 4), listOf(7)), days.map { day -> day.games.map { it.id } })
            assertEquals(listOf(2, 0), days.map { it.more })
            assertEquals(listOf(6, 1), days.map { it.gameCount })
            assertTrue(days.flatMap { it.games.toList() }.all { it.labelKind == null }, "the day says when")
            assertEquals(today.dayOfWeek.name, days.first().weekday)
            assertEquals(7, view.outThisWeek)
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
    fun aCardsCoverCarriesTheAddressesOfIgdbsThreeCoverSizes() {
        val cover = "https://images.igdb.com/igdb/image/upload/t_720p/c3.jpg"
        val image = assertNotNull(GameCard(GameCardModel(3, "G", cover)).image)

        assertEquals(cover, image.src)
        assertEquals(
            listOf(
                ImageSize.CoverSmall2x to "https://images.igdb.com/igdb/image/upload/t_cover_small_2x/c3.jpg",
                ImageSize.CoverBig to "https://images.igdb.com/igdb/image/upload/t_cover_big/c3.jpg",
                ImageSize.CoverP720 to cover,
            ),
            image.variants.map { it.size to it.url },
        )
        assertNull(GameCard(GameCardModel(4, "G", "")).image)
    }

    @Test
    fun aFixtureBuildsSampleAddressReachesTypeScriptUnchanged() {
        // The sample image drawn for such an address is TypeScript's (fixtureImages.test.ts); Kotlin only passes it on.
        val sample = "https://fixtures.invalid/igdb/image/upload/t_720p/cover-102.webp"
        val image = assertNotNull(coverSources(sample))

        assertEquals(sample, image.src)
        assertTrue(image.variants.all { it.url.startsWith("https://fixtures.invalid/") })
    }
}
