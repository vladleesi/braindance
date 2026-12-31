// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryBackend
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.data.library.Seen
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val SHELF = "v1/me/library"
private const val LIST_GAMES = "v1/me/lists/$LIST/games"

/** A page that read further than its first keeps the player's place when it reads again behind what it shows. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryPlaceKeptTest : ViewModelTest() {
    private val backend = FakeLibraryBackend(dispatcher)
    private val session = MutableStateFlow<AuthState>(AuthState.SignedIn("ann"))
    private val scope = CoroutineScope(dispatcher + Job())
    private val repository =
        RemoteLibraryRepository(backend.remote, session, endSession = {}, scope = scope, analytics = noAnalytics)

    private fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                block()
            } finally {
                repository.close()
                scope.coroutineContext[Job]?.cancel()
            }
        }

    private fun games(count: Long) {
        backend.lists[LIST] = mutableMapOf("name" to "Co-op", "description" to null)
        for (id in 1L..count) backend.statuses[id] = "backlog"
        backend.members[LIST] = (1L..count).toMutableSet()
    }

    private fun Seen.asked(name: String): String? =
        query.split('&').firstOrNull { it.startsWith("$name=") }?.substringAfter('=')

    /** How many games each read of [path] asked for, and whether it continued from a cursor. */
    private fun pagesRead(
        path: String,
        after: Int,
    ) = backend.seen
        .drop(after)
        .filter { it.path == path && it.method == "GET" }
        .map { it.asked("limit") to (it.asked("cursor") != null) }

    private fun LibraryViewModel.shownIds() =
        state.value.pager
            ?.items
            .orEmpty()
            .map { it.gameId }

    private fun LibraryListViewModel.shownIds() =
        state.value.pager
            ?.items
            .orEmpty()
            .map { it.gameId }

    private fun TestScope.shelfReadTo(pages: Int) =
        LibraryViewModel(LibrarySection.All, repository).apply {
            load()
            revalidate()
            advanceUntilIdle()
            repeat(pages - 1) {
                loadMore()
                advanceUntilIdle()
            }
        }

    private suspend fun TestScope.changeHere(game: Long) {
        repository.readGame(game)
        repository.setStatus(game, LibraryStatus.Playing)
        advanceUntilIdle()
    }

    @Test
    fun aShelfReadAgainBehindItsGamesAsksForAllOfThemAtOnce() =
        test {
            games(130)
            val page = shelfReadTo(pages = 2)
            assertEquals((1L..96L).toList(), page.shownIds())
            changeHere(70)
            val before = backend.seen.size

            page.hide()
            page.revalidate()
            advanceUntilIdle()

            assertEquals(listOf<Pair<String?, Boolean>>("96" to false), pagesRead(SHELF, before))
            assertEquals((1L..96L).toList(), page.shownIds())

            page.loadMore()
            advanceUntilIdle()

            assertEquals(listOf<Pair<String?, Boolean>>("96" to false, "48" to true), pagesRead(SHELF, before))
            assertEquals((1L..130L).toList(), page.shownIds())
        }

    @Test
    fun aShelfOfMoreThanAHundredGamesComesBackWithAHundred() =
        test {
            games(150)
            val page = shelfReadTo(pages = 3)
            changeHere(70)
            val before = backend.seen.size

            page.hide()
            page.revalidate()
            advanceUntilIdle()

            assertEquals(listOf<Pair<String?, Boolean>>("100" to false), pagesRead(SHELF, before))
            assertEquals((1L..100L).toList(), page.shownIds())
            page.loadMore()
            advanceUntilIdle()
            assertEquals((1L..148L).toList(), page.shownIds())
        }

    @Test
    fun aListReadAgainBehindItsGamesKeepsThemToo() =
        test {
            games(130)
            val list =
                LibraryListViewModel(LIST, repository).apply {
                    load()
                    revalidate()
                    advanceUntilIdle()
                    loadMore()
                    advanceUntilIdle()
                }
            backend.changedElsewhere(200, "backlog")
            val before = backend.seen.size

            list.hide()
            list.revalidate()
            advanceUntilIdle()

            assertEquals(listOf<Pair<String?, Boolean>>("96" to false), pagesRead(LIST_GAMES, before))
            assertEquals((1L..96L).toList(), list.shownIds())
        }
}
