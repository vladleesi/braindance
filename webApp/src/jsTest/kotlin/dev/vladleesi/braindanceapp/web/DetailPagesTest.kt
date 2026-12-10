// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.utils.eventTimeRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What the detail pages read: event dates as the web design writes them, and a fixture build's game images and video
 * stills.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DetailPagesTest : FacadeTest() {
    @Test
    fun anEventDatedByItsDayDropsTheTimeTheAppsAdd() =
        runFacadeTest {
            val screen = app { json(EVENTS) }.openEvents().alsoDisposeLater { dispose() }
            runCurrent()

            val ended =
                screen.state
                    .get()
                    .past
                    .single()
            assertEquals(EventDateKind.Absolute, ended.dateKind)
            assertEquals(ended.startDay, ended.dayValue)
            assertTrue(ended.dateValue.length > ended.dayValue.length, "${ended.dateValue} | ${ended.dayValue}")
            assertTrue(ended.dateValue.startsWith(ended.dayValue), "${ended.dateValue} | ${ended.dayValue}")
        }

    @Test
    fun anEventDatedRelativelyKeepsItsLabel() =
        runFacadeTest {
            val screen = app { json(EVENTS) }.openEvents().alsoDisposeLater { dispose() }
            runCurrent()

            val upcoming =
                screen.state
                    .get()
                    .liveAndUpcoming
                    .single()
            assertNotEquals(EventDateKind.Absolute, upcoming.dateKind)
            assertEquals(upcoming.dateValue, upcoming.dayValue)
        }

    @Test
    fun anEventThatEndsTheSameDayRunsFromItsStartToItsEnd() =
        runFacadeTest {
            val screen = app { json(EVENTS) }.openEvents().alsoDisposeLater { dispose() }
            runCurrent()

            val ended =
                screen.state
                    .get()
                    .past
                    .single()
            val end = assertNotNull(ended.endTime)
            assertEquals(eventTimeRange(ended.startTime, end), ended.timeRange)
            val upcoming =
                screen.state
                    .get()
                    .liveAndUpcoming
                    .single()
            assertNull(upcoming.endTime)
            assertEquals(upcoming.startTime, upcoming.timeRange)
        }

    @Test
    fun aFixtureBuildDrawsEveryGameImageAndNoOtherBuildDoes() =
        runFacadeTest {
            val fixtures =
                app(config = testConfig(apiBaseUrl = "https://fixtures.invalid")) { request ->
                    if (request.url.encodedPath == "/v1/games/details") json(FIXTURE_GAME) else json("[]")
                }.openGame(42).alsoDisposeLater { dispose() }
            runCurrent()
            val drawn = assertNotNull(fixtures.state.get().game)
            val images =
                listOfNotNull(drawn.backdrop?.src, drawn.cover?.src) +
                    drawn.media.flatMap { listOfNotNull(it.thumb, it.preview.src, it.original, it.hdPoster) } +
                    drawn.related.flatMap { group -> group.games.mapNotNull { it.cover?.src } }
            // Two images of the game, three of the screenshot, three stills of the video, and the related cover.
            assertEquals(9, images.size, images.toString())
            assertTrue(images.all { it.startsWith("data:image/svg+xml,") }, images.toString())
            assertNull(drawn.backdrop?.srcSet)
            assertTrue(drawn.media.all { it.preview.srcSet == null })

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
            assertNotNull(loaded.backdrop?.srcSet)
            assertNotNull(screenshot.preview.srcSet)
            assertFalse(screenshot.preview.src.startsWith("data:"))
            assertEquals("https://i.ytimg.com/vi/fx000042v01/mqdefault.jpg", video.thumb)
            assertEquals("https://i.ytimg.com/vi/fx000042v01/hqdefault.jpg", video.preview.src)
            assertEquals("https://i.ytimg.com/vi/fx000042v01/maxresdefault.jpg", video.hdPoster)
        }

    private companion object {
        // Dec 1, 2025 at noon UTC: ended, four hours long. Upcoming: a day from the real clock, without an end.
        const val PAST_START = 1_764_590_400L
        val upcomingStart =
            kotlin.time.Clock.System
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
