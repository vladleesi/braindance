// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals

/** A Library page beside an import: its counts are the server's, and its games are read when the server changed. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class LibraryBehindAnImportTest : ImportFixture() {
    /** The Library page on the screen. */
    private fun TestScope.shown() =
        LibraryViewModel(LibrarySection.All, library).apply {
            load()
            revalidate()
            advanceUntilIdle()
        }

    /** The Library page as the player saw it before going to the import. */
    private fun TestScope.left() = shown().apply { hide() }

    private fun LibraryViewModel.shownIds() =
        state.value.pager
            ?.items
            .orEmpty()
            .map { it.gameId }
            .toSet()

    private fun TestScope.shownAgain(page: LibraryViewModel) {
        page.hide()
        page.revalidate()
        advanceUntilIdle()
    }

    private fun assertCounts(page: LibraryViewModel) {
        val held = server.library(ANN).values
        val collection = held.filter { it != "wishlist" }
        val summary = checkNotNull(page.state.value.summary)
        assertEquals(collection.size, summary.collectionTotal, "the collection")
        assertEquals(held.size - collection.size, summary.wishlistCount, "the wishlist")
        for (status in LibraryStatus.entries - LibraryStatus.Wishlist) {
            assertEquals(collection.count { it == status.apiName }, summary.counts[status] ?: 0, status.name)
        }
    }

    /** Another device adds a game, and the page is shown again. */
    private fun TestScope.assertShowsWhatAnotherDeviceAdds(page: LibraryViewModel) {
        server.library(ANN)[ELSEWHERE] = "backlog"

        shownAgain(page)

        assertEquals(server.library(ANN).filterValues { it != "wishlist" }.keys, page.shownIds())
        assertCounts(page)
    }

    @Test
    fun twoChangesAnsweredAroundAnImportLeaveTheServersCounts() =
        test {
            server.library(ANN)[2L] = "backlog"
            open()
            val page = shown()
            val batch = CompletableDeferred<Unit>()
            server.batches += Batch.SaveThenHold(batch)
            pickAndImport(1..1)
            runCurrent()
            val first = CompletableDeferred<Unit>().also { server.entryGates[1L] = it }
            val second = CompletableDeferred<Unit>().also { server.entryGates[2L] = it }
            library.readGame(1L)
            library.readGame(2L)
            library.setStatus(1L, LibraryStatus.Completed)
            runCurrent()

            batch.complete(Unit)
            runCurrent()
            library.setStatus(2L, LibraryStatus.Playing)
            runCurrent()
            val shelf = CompletableDeferred<Unit>().also { server.shelfGate = it }
            first.complete(Unit)
            runCurrent()
            shelf.complete(Unit)
            server.shelfGate = null
            second.complete(Unit)
            advanceUntilIdle()
            shownAgain(page)

            assertCounts(page)
        }

    @Test
    fun aGameAddedElsewhereShowsAfterAnImportThatNeverReachedTheServer() =
        test {
            open()
            val page = shown()
            server.batches += List(3) { Batch.Refuse(HttpStatusCode.BadGateway, "x") }
            pickAndImport(1..2)
            advanceUntilIdle()

            assertShowsWhatAnotherDeviceAdds(page)
        }

    @Test
    fun aGameAddedElsewhereShowsAfterAnImportThatAddedNothing() =
        test {
            server.library(ANN)[1L] = "wishlist"
            open()
            pick(1..1)
            review()
            // Another device moves it to the collection after the review, so the batch leaves it as it is.
            server.library(ANN)[1L] = "playing"
            val page = shown()
            import.startImport()
            advanceUntilIdle()

            assertShowsWhatAnotherDeviceAdds(page)
        }

    @Test
    fun aRetriedOverviewAfterAnImportReadsTheGamesAddedElsewhere() =
        test {
            open()
            val page = left()
            pickAndImport(1..1)
            advanceUntilIdle()
            server.overviewFails = true
            shownAgain(page)
            server.library(ANN)[ELSEWHERE] = "backlog"
            server.overviewFails = false

            page.retry()
            advanceUntilIdle()

            assertEquals(setOf(1L, ELSEWHERE), page.shownIds())
        }

    @Test
    fun anOverviewThatFailedOnTheFirstShowIsFollowedByTheGames() =
        test {
            server.overviewFails = true
            open()
            val page = left()
            server.library(ANN)[ELSEWHERE] = "backlog"
            server.overviewFails = false

            shownAgain(page)

            assertEquals(setOf(ELSEWHERE), page.shownIds())
        }

    /** A batch that was refused is over, so a later change is counted at once again. */
    @Test
    fun aRefusedBatchNoLongerHoldsBackTheCounts() =
        test {
            server.library(ANN)[9L] = "backlog"
            open()
            server.batches += Batch.Refuse(HttpStatusCode.Conflict, "import_closed")
            pickAndImport(1..1)
            advanceUntilIdle()
            val page = left()
            val answer = CompletableDeferred<Unit>().also { server.entryGate = it }

            library.readGame(9L)
            library.setStatus(9L, LibraryStatus.Playing)
            runCurrent()

            assertEquals(
                1,
                page.state.value.summary
                    ?.counts
                    ?.get(LibraryStatus.Playing),
            )
            answer.complete(Unit)
            advanceUntilIdle()
            assertCounts(page)
        }

    @Test
    fun aChangeThatEndsAfterItsBatchCostsOneReadThatAnOpenPageJoins() =
        test {
            open()
            // An open page on the main dispatcher reads as soon as it is told, within the call that tells it.
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                library.onImported { launch(start = CoroutineStart.UNDISPATCHED) { library.refreshSummary() } }
            }
            val batch = CompletableDeferred<Unit>()
            server.batches += Batch.SaveThenHold(batch)
            pickAndImport(1..1)
            runCurrent()
            val answer = CompletableDeferred<Unit>().also { server.entryGate = it }
            library.readGame(1L)
            library.setStatus(1L, LibraryStatus.Completed)
            runCurrent()
            batch.complete(Unit)
            runCurrent()
            server.requests.clear()

            answer.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, server.requests.count { it.startsWith("GET v1/me/library/overview") })
        }

    /** The server applies a change as it receives it, so an overview read before the answer already counts it. */
    @Test
    fun aChangeThatAnOverviewAlreadyCountsIsNotCountedAgain() =
        test {
            server.library(ANN)[9L] = "backlog"
            open()
            val page = left()
            library.readGame(9L)
            val answer = CompletableDeferred<Unit>().also { server.entryGate = it }
            library.setStatus(9L, LibraryStatus.Playing)
            runCurrent()

            shownAgain(page)
            assertCounts(page)
            answer.complete(Unit)
            advanceUntilIdle()
            assertCounts(page)
            shownAgain(page)

            assertCounts(page)
        }

    private companion object {
        const val ELSEWHERE = 900L
    }
}
