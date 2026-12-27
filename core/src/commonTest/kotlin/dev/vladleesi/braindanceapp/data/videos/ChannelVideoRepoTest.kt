// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.videos

import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The channel's newest video is an extra on the About page, so everything but a usable video comes back as null. */
class ChannelVideoRepoTest {
    private val dispatcher = StandardTestDispatcher()
    private val requests = mutableListOf<HttpRequestData>()

    private fun repo(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        ChannelVideoRepo(
            ChannelVideoRemote(
                mockBackendClient(dispatcher) { request ->
                    requests += request
                    handler(request)
                },
            ),
        )

    private fun answering(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ) = repo { respondJson(body, status) }

    @Test
    fun aUsableVideoComesBackWithItsTitle() =
        runTest(dispatcher) {
            val video = answering("""[{"id":"dQw4w9WgXcQ","title":"Release roundup"}]""").latestVideo()
            assertEquals(ChannelVideo("dQw4w9WgXcQ", "Release roundup"), video)
        }

    @Test
    fun theRequestIsOneGetWithoutAQuery() =
        runTest(dispatcher) {
            answering("[]").latestVideo()
            val request = requests.single()
            assertEquals("/v1/videos/latest", request.url.encodedPath)
            assertTrue(request.url.parameters.isEmpty())
        }

    @Test
    fun anIdAroundItsWhitespaceIsKeptWithoutIt() =
        runTest(dispatcher) {
            val video = answering("""[{"id":" dQw4w9WgXcQ ","title":"A"}]""").latestVideo()
            assertEquals("dQw4w9WgXcQ", video?.id)
        }

    @Test
    fun noVideoAnEmptyListAndAMissingRouteAreNull() =
        runTest(dispatcher) {
            assertNull(answering("[]").latestVideo())
            assertNull(answering("{}", HttpStatusCode.NotFound).latestVideo())
        }

    @Test
    fun serverErrorsAndLostConnectionsAreNull() =
        runTest(dispatcher) {
            assertNull(answering("{}", HttpStatusCode.BadGateway).latestVideo())
            assertNull(answering("{}", HttpStatusCode.TooManyRequests).latestVideo())
            assertNull(repo { throw IOException("offline") }.latestVideo())
        }

    @Test
    fun anAnswerThatIsNotAListOfVideosIsNull() =
        runTest(dispatcher) {
            assertNull(answering("""{"id":"dQw4w9WgXcQ","title":"A"}""").latestVideo())
            assertNull(answering("""[{"id":"dQw4w9WgXcQ"}]""").latestVideo())
            assertNull(answering("not json").latestVideo())
        }

    @Test
    fun anIdThatIsNotAYouTubeIdIsNull() =
        runTest(dispatcher) {
            listOf("short", "dQw4w9WgXcQx", "dQw4w9 gXcQ", "../../etc/p", "dQw4w9WgXc?", "").forEach { id ->
                assertNull(answering("""[{"id":"$id","title":"A"}]""").latestVideo(), id)
            }
        }

    @Test
    fun aBlankTitleIsNull() =
        runTest(dispatcher) {
            assertNull(answering("""[{"id":"dQw4w9WgXcQ","title":"   "}]""").latestVideo())
        }

    @Test
    fun theFirstUsableVideoWinsOverAnUnusableOne() =
        runTest(dispatcher) {
            val video =
                answering("""[{"id":"bad","title":"A"},{"id":"dQw4w9WgXcQ","title":"B"}]""").latestVideo()
            assertEquals("B", video?.title)
        }

    @Test
    fun cancellingTheCallerCancelsTheRequestAndIsNotAFailure() =
        runTest(dispatcher) {
            val release = CompletableDeferred<Unit>()
            val pending =
                async {
                    repo {
                        release.await()
                        respondJson("""[{"id":"dQw4w9WgXcQ","title":"A"}]""")
                    }.latestVideo()
                }
            runCurrent()
            pending.cancel()
            release.complete(Unit)
            runCurrent()
            assertTrue(pending.isCancelled)
        }
}
