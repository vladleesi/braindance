// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.utils.eventTimeRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

/**
 * What the detail pages read: event dates as the web design writes them, and a fixture build's game images and video
 * stills.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DetailPagesTest : FacadeTest() {
    @Test
    fun anEventDatedByItsDayHasItsStartDayWithoutTheTimeTheAppsAdd() =
        runFacadeTest {
            val screen = app { json(EVENTS) }.openEvents().alsoDisposeLater { dispose() }
            runCurrent()

            val ended =
                screen.state
                    .get()
                    .events
                    .single { it.status == EventStatusKey.Ended }
            assertEquals(EventDateKind.Absolute, ended.dateKind)
            assertTrue(ended.dateValue.length > ended.startDay.length, "${ended.dateValue} | ${ended.startDay}")
            assertTrue(ended.dateValue.startsWith(ended.startDay), "${ended.dateValue} | ${ended.startDay}")
        }

    @Test
    fun anEventDatedRelativelyIsNotDatedByItsDay() =
        runFacadeTest {
            val screen = app { json(EVENTS) }.openEvents().alsoDisposeLater { dispose() }
            runCurrent()

            val upcoming =
                screen.state
                    .get()
                    .events
                    .single { it.status != EventStatusKey.Ended }
            assertNotEquals(EventDateKind.Absolute, upcoming.dateKind)
        }

    @Test
    fun anEventThatEndsTheSameDayRunsFromItsStartToItsEnd() =
        runFacadeTest {
            val screen = app { json(EVENTS) }.openEvents().alsoDisposeLater { dispose() }
            runCurrent()

            val ended =
                screen.state
                    .get()
                    .events
                    .single { it.status == EventStatusKey.Ended }
            val end = assertNotNull(ended.endTime)
            assertEquals(eventTimeRange(ended.startTime, end), ended.timeRange)
            val upcoming =
                screen.state
                    .get()
                    .events
                    .single { it.status != EventStatusKey.Ended }
            assertNull(upcoming.endTime)
            assertEquals(upcoming.startTime, upcoming.timeRange)
        }

    @Test
    fun everyGameImageReachesTypeScriptAsItsRealAddressInAFixtureBuildToo() =
        runFacadeTest {
            // Drawing a sample for a fixture build's addresses is TypeScript's (fixtureImages.test.ts).
            val fixtures =
                app(config = testConfig(apiBaseUrl = "https://fixtures.invalid")) { request ->
                    if (request.url.encodedPath == "/v1/games/details") json(FIXTURE_GAME) else json("[]")
                }.openGame(42).alsoDisposeLater { dispose() }
            runCurrent()
            val fixtureGame = assertNotNull(fixtures.state.get().game)
            val fixtureImages =
                listOfNotNull(fixtureGame.backdrop?.src, fixtureGame.cover?.src) +
                    fixtureGame.media.flatMap { listOfNotNull(it.thumb, it.preview.src, it.original, it.hdPoster) } +
                    fixtureGame.related.flatMap { group -> group.games.mapNotNull { it.cover?.src } }
            // Two images of the game, three of the screenshot, three stills of the video, and the related cover.
            assertEquals(9, fixtureImages.size, fixtureImages.toString())
            assertTrue(fixtureImages.none { it.startsWith("data:") }, fixtureImages.toString())

            val real =
                app { request ->
                    if (request.url.encodedPath == "/v1/games/details") json(FIXTURE_GAME) else json("[]")
                }.openGame(42).alsoDisposeLater { dispose() }
            runCurrent()
            val loaded = assertNotNull(real.state.get().game)
            val screenshot = loaded.media.single { it.kind == MediaKind.Screenshot }
            val video = loaded.media.single { it.kind == MediaKind.Video }
            val related =
                loaded.related
                    .single()
                    .games
                    .single()
            val addresses =
                listOfNotNull(loaded.backdrop?.src, screenshot.thumb, screenshot.preview.src, related.cover?.src)
            assertEquals(4, addresses.size, addresses.toString())
            assertTrue(addresses.all { it.startsWith("https://fixtures.invalid/igdb/") }, addresses.toString())
            assertTrue(addresses[0].contains("screenshot-3."), addresses[0])
            assertTrue(addresses[3].contains("cover-7."), addresses[3])
            assertEquals(
                listOf(
                    ImageSize.ScreenshotMed,
                    ImageSize.ScreenshotBig,
                    ImageSize.ScreenshotP720,
                    ImageSize.ScreenshotP1080,
                    ImageSize.ScreenshotP1080Double,
                ),
                loaded.backdrop?.variants?.map { it.size },
            )
            assertEquals(
                listOf(ImageSize.ScreenshotP720, ImageSize.ScreenshotP1080),
                screenshot.preview.variants.map { it.size },
            )
            assertEquals("https://i.ytimg.com/vi/fx000042v01/mqdefault.jpg", video.thumb)
            assertEquals("https://i.ytimg.com/vi/fx000042v01/hqdefault.jpg", video.preview.src)
            assertEquals("https://i.ytimg.com/vi/fx000042v01/maxresdefault.jpg", video.hdPoster)
        }

    @Test
    fun aboutNamesEveryThemeInItsLastRowAndLeavesTheRowOutWithoutThemes() =
        runFacadeTest {
            val themed = 42
            val themes = ""","themes":[{"id":1,"name":"Action"},{"id":38,"name":"Open world"}]"""
            val app =
                app { request ->
                    val id = request.url.parameters["id"]?.toInt()
                    if (request.url.encodedPath == "/v1/games/details") {
                        val modes = """"game_modes":[{"id":1,"name":"Single player"}]"""
                        json("""[{"id":$id,"name":"Game",$modes${if (id == themed) themes else ""}}]""")
                    } else {
                        json("[]")
                    }
                }

            fun factsOf(id: Int): List<Pair<FactKey, String>> {
                val game = app.openGame(id).alsoDisposeLater { dispose() }
                runCurrent()
                return assertNotNull(game.state.get().game).facts.map { it.label to it.value }
            }

            val modes = FactKey.Modes to "Single player"
            assertEquals(listOf(modes, FactKey.Themes to "Action, Open world"), factsOf(themed))
            assertEquals(listOf(modes), factsOf(43))
        }

    private companion object {
        // Dec 1, 2025 at noon UTC: ended, four hours long. Upcoming: a day from the real clock, without an end.
        const val PAST_START = 1_764_590_400L
        val upcomingStart =
            Clock.System
                .now()
                .epochSeconds + 2 * 24 * 60 * 60

        val EVENTS =
            """[
                {"id":1,"name":"Past show","start_time":$PAST_START,"end_time":${PAST_START + 4 * 60 * 60}},
                {"id":2,"name":"Next show","start_time":$upcomingStart}
            ]"""

        const val FIXTURE_GAME =
            """[{"id":42,"name":"Sample",
                "cover":{"id":5,"url":"//fixtures.invalid/igdb/image/upload/t_thumb/cover-5.jpg"},
                "backdrop":{"id":3,"url":"//fixtures.invalid/igdb/image/upload/t_thumb/screenshot-3.jpg"},
                "screenshots":[{"id":4,"animated":false,"url":"//fixtures.invalid/igdb/image/upload/t_thumb/screenshot-4.jpg"}],
                "videos":[{"id":9,"video_id":"fx000042v01"}],
                "family":{"extras":[{"id":7,"name":"Extra","kind":"dlc",
                    "cover":{"id":7,"url":"//fixtures.invalid/igdb/image/upload/t_thumb/cover-7.jpg"}}]}
            }]"""
    }
}
