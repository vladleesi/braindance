// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

private const val VIDEO = """[{"id":"dQw4w9WgXcQ","title":"Release roundup"}]"""

/** The About page's newest video through the facade: what the page is handed, and what it never is. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class AboutFacadeTest : FacadeTest() {
    @Test
    fun openingTheScreenSendsNothingAndTheCardAsksOnceHoweverOftenItAsks() =
        runFacadeTest {
            val about = app { json(VIDEO) }.openAbout()
            advanceUntilIdle()
            assertEquals(emptyList(), requests)
            assertNull(about.latestVideo.get())

            repeat(3) { about.loadLatestVideo() }
            advanceUntilIdle()
            about.loadLatestVideo()
            advanceUntilIdle()
            assertEquals(listOf("GET /v1/videos/latest"), requests)
            assertNotNull(about.latestVideo.get())
        }

    @Test
    fun theVideoIsNullUntilItArrivesAndThenHasItsTitleStillsAndWatchAddress() =
        runFacadeTest {
            val about = app { json(VIDEO) }.openAbout()
            about.loadLatestVideo()
            assertNull(about.latestVideo.get())
            advanceUntilIdle()

            val video = assertNotNull(about.latestVideo.get())
            assertEquals("Release roundup", video.title)
            assertEquals(MediaKind.Video, video.media.kind)
            assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", video.media.watchUrl)
            assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg", video.media.hdPoster)
            assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", video.media.preview.src)
            assertEquals(1, requestsTo("/v1/videos/latest"), "one request, and none with a query")
            assertEquals(listOf("GET /v1/videos/latest"), requests)
        }

    @Test
    fun theViewIsTheSameInstanceUntilTheVideoChanges() =
        runFacadeTest {
            val about = app { json(VIDEO) }.openAbout()
            about.loadLatestVideo()
            advanceUntilIdle()
            assertSame(about.latestVideo.get(), about.latestVideo.get())
        }

    @Test
    fun noVideoAMissingRouteAFailureAndAnUnusableAnswerAllLeaveTheVideoNull() =
        runFacadeTest {
            val answers =
                listOf(
                    "[]" to HttpStatusCode.OK,
                    "{}" to HttpStatusCode.NotFound,
                    "{}" to HttpStatusCode.BadGateway,
                    "{}" to HttpStatusCode.TooManyRequests,
                    """[{"id":"not an id","title":"A"}]""" to HttpStatusCode.OK,
                    """[{"id":"dQw4w9WgXcQ","title":" "}]""" to HttpStatusCode.OK,
                    "not json" to HttpStatusCode.OK,
                )
            for ((body, status) in answers) {
                val about = app { json(body, status) }.openAbout()
                about.loadLatestVideo()
                advanceUntilIdle()
                assertNull(about.latestVideo.get(), "$status $body")
            }
        }

    @Test
    fun anAnswerThatArrivesAfterThePageWasDisposedChangesNothing() =
        runFacadeTest {
            val about =
                app {
                    delay(5_000)
                    json(VIDEO)
                }.openAbout()
            about.loadLatestVideo()
            runCurrent()
            about.dispose()
            about.dispose()
            advanceUntilIdle()
            assertNull(about.latestVideo.get())
        }

    @Test
    fun aScreenDisposedBeforeTheCardAskedNeverAsks() =
        runFacadeTest {
            val about = app { json(VIDEO) }.openAbout()
            about.dispose()
            about.loadLatestVideo()
            advanceUntilIdle()
            assertEquals(emptyList(), requests)
            assertNull(about.latestVideo.get())
        }
}
