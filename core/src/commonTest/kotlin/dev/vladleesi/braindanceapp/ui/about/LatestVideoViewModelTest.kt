// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.about

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.vladleesi.braindanceapp.data.videos.ChannelVideo
import dev.vladleesi.braindanceapp.data.videos.ChannelVideoRemote
import dev.vladleesi.braindanceapp.data.videos.ChannelVideoRepo
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/** The About page shows nothing for the video until one arrives, and nothing late once the page is gone. */
class LatestVideoViewModelTest : ViewModelTest() {
    private val store = ViewModelStore()

    private val requests = mutableListOf<String>()

    private fun open(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): LatestVideoViewModel {
        val repo =
            ChannelVideoRepo(
                ChannelVideoRemote(
                    mockBackendClient(dispatcher) { request ->
                        requests += request.url.encodedPath
                        handler(request)
                    },
                ),
            )
        val factory = viewModelFactory { initializer { LatestVideoViewModel(repo) } }
        return ViewModelProvider.create(store, factory)[LatestVideoViewModel::class]
    }

    @Test
    fun theVideoIsNullUntilItArrivesAndThenNamesTheVideoAndItsTitle() =
        runTest(dispatcher) {
            val viewModel = open { respondJson("""[{"id":"dQw4w9WgXcQ","title":"Release roundup"}]""") }
            viewModel.load()
            assertNull(viewModel.latestVideo.value)
            advanceUntilIdle()
            assertEquals(ChannelVideo("dQw4w9WgXcQ", "Release roundup"), viewModel.latestVideo.value)
        }

    @Test
    fun noVideoAndAFailedRequestStayNull() =
        runTest(dispatcher) {
            val empty = open { respondJson("[]") }
            empty.load()
            advanceUntilIdle()
            assertNull(empty.latestVideo.value)
            val failed = open { respondJson("{}", HttpStatusCode.BadGateway) }
            failed.load()
            advanceUntilIdle()
            assertNull(failed.latestVideo.value)
        }

    @Test
    fun anAnswerThatArrivesAfterThePageWentChangesNothing() =
        runTest(dispatcher) {
            val release = CompletableDeferred<Unit>()
            val viewModel =
                open {
                    release.await()
                    respondJson("""[{"id":"dQw4w9WgXcQ","title":"Late"}]""")
                }
            viewModel.load()
            runCurrent()
            store.clear()
            release.complete(Unit)
            advanceUntilIdle()
            assertNull(viewModel.latestVideo.value)
        }

    @Test
    fun nothingIsAskedForUntilTheCardAsksAndThenOnlyOnceHoweverOftenItAsks() =
        runTest(dispatcher) {
            val viewModel = open { respondJson("""[{"id":"dQw4w9WgXcQ","title":"Release roundup"}]""") }
            advanceUntilIdle()
            assertEquals(emptyList(), requests)
            assertNull(viewModel.latestVideo.value)

            repeat(3) { viewModel.load() }
            advanceUntilIdle()
            val video = viewModel.latestVideo.value
            repeat(2) { viewModel.load() }
            advanceUntilIdle()
            assertEquals(listOf("/v1/videos/latest"), requests)
            assertSame(video, viewModel.latestVideo.value)
        }

    @Test
    fun aPageThatWentBeforeItAskedNeverAsks() =
        runTest(dispatcher) {
            val viewModel = open { respondJson("[]") }
            store.clear()
            viewModel.load()
            advanceUntilIdle()
            assertEquals(emptyList(), requests)
        }
}
