// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryBackend
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.RemoteLibraryRepository
import dev.vladleesi.braindanceapp.data.library.Reply
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val GAME = 7L
private const val OTHER = 8L
private const val LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val OVERVIEW = "v1/me/library/overview"
private const val SHELF = "v1/me/library"
private const val LIST_GAMES = "v1/me/lists/$LIST/games"

/** What a library page reads when it is shown again, from a server that answers 304 to an unchanged overview. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryShownAgainTest : ViewModelTest() {
    private val backend = FakeLibraryBackend(dispatcher)
    private val session = MutableStateFlow<AuthState>(AuthState.SignedIn("ann"))
    private val scope = CoroutineScope(dispatcher + Job())
    private val repository =
        RemoteLibraryRepository(backend.remote, session, endSession = {}, scope = scope, analytics = noAnalytics)

    /** While set, the overview cannot be read. */
    private var overviewFails = false
    private var shelfFails = false

    private fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            backend.lists[LIST] = mutableMapOf("name" to "Co-op", "description" to null)
            backend.intercept = { call ->
                val current = "\"s${backend.etag}\""
                val unavailable = FakeLibraryBackend.error(HttpStatusCode.ServiceUnavailable, "unavailable")
                when {
                    call.path == SHELF && call.method == "GET" -> unavailable.takeIf { shelfFails }
                    call.path != OVERVIEW -> null
                    overviewFails -> unavailable
                    call.ifNoneMatch == current -> Reply(HttpStatusCode.NotModified, "", mapOf("ETag" to current))
                    else -> null
                }
            }
            try {
                block()
            } finally {
                repository.close()
                scope.coroutineContext[Job]?.cancel()
            }
        }

    private fun reads(path: String) = backend.seen.count { it.path == path && it.method == "GET" }

    private fun LibraryViewModel.shownIds() =
        state.value.pager
            ?.items
            .orEmpty()
            .map { it.gameId }

    /** A page that was shown and left. */
    private fun TestScope.left(section: LibrarySection = LibrarySection.All) =
        LibraryViewModel(section, repository).apply {
            load()
            revalidate()
            advanceUntilIdle()
            hide()
        }

    private fun TestScope.leftList() =
        LibraryListViewModel(LIST, repository).apply {
            load()
            revalidate()
            advanceUntilIdle()
            hide()
        }

    private fun LibraryListViewModel.shownIds() =
        state.value.pager
            ?.items
            .orEmpty()
            .map { it.gameId }

    /** Another tab or device puts the game in the library, and on the list. */
    private fun addedElsewhere(game: Long = GAME) {
        backend.changedElsewhere(game, "backlog")
        backend.members.getOrPut(LIST) { mutableSetOf() } += game
        backend.etag += 1
    }

    @Test
    fun anUnchangedOverviewReadsNoGames() =
        test {
            val page = left()
            val list = leftList()
            val before = Triple(reads(OVERVIEW), reads(SHELF), reads(LIST_GAMES))

            page.revalidate()
            advanceUntilIdle()
            list.revalidate()
            advanceUntilIdle()

            assertEquals(
                before.copy(first = before.first + 2),
                Triple(reads(OVERVIEW), reads(SHELF), reads(LIST_GAMES)),
            )
        }

    @Test
    fun gamesThatCameElsewhereShowOnReturn() =
        test {
            val page = left()
            assertEquals(emptyList(), page.shownIds())
            addedElsewhere()

            page.revalidate()
            advanceUntilIdle()

            assertEquals(listOf(GAME), page.shownIds())
            assertEquals(
                1,
                page.state.value.summary
                    ?.collectionTotal,
            )
        }

    @Test
    fun aListShowsTheGamesThatCameElsewhere() =
        test {
            val list = leftList()
            addedElsewhere()

            list.revalidate()
            advanceUntilIdle()

            assertEquals(listOf(GAME), list.shownIds())
        }

    @Test
    fun aRefreshThatFailsKeepsTheGamesAndSaysSo() =
        test {
            addedElsewhere()
            val page = left()
            addedElsewhere(game = GAME + 1)
            shelfFails = true

            page.revalidate()
            advanceUntilIdle()

            assertEquals(listOf(GAME), page.shownIds())
            assertEquals(
                true,
                page.state.value.pager
                    ?.reloadFailed,
            )

            shelfFails = false
            page.retry()
            advanceUntilIdle()

            assertEquals(setOf(GAME, GAME + 1), page.shownIds().toSet())
        }

    /**
     * The overview's validator does not say whose change it was, so the player's own change costs one read of the
     * games, and only one.
     */
    @Test
    fun aChangeMadeHereReadsTheGamesOnce() =
        test {
            val page = left()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            val before = reads(SHELF)

            page.revalidate()
            advanceUntilIdle()
            page.hide()
            page.revalidate()
            advanceUntilIdle()

            assertEquals(before + 1, reads(SHELF))
        }

    @Test
    fun aRetriedOverviewThatFindsTheLibraryChangedReadsTheGamesToo() =
        test {
            val page = left()
            overviewFails = true
            page.revalidate()
            advanceUntilIdle()
            assertTrue(page.state.value.summaryFailed)
            addedElsewhere()
            overviewFails = false

            page.retry()
            advanceUntilIdle()

            assertEquals(false, page.state.value.summaryFailed)
            assertEquals(listOf(GAME), page.shownIds())
        }

    /** Shows the page again after another device added a game, and expects to find it. */
    private fun TestScope.assertShowsAGameAddedElsewhere(page: LibraryViewModel) {
        addedElsewhere()
        page.hide()

        page.revalidate()
        advanceUntilIdle()

        assertTrue(GAME in page.shownIds(), "the game added elsewhere")
    }

    @Test
    fun aGameAddedElsewhereShowsAfterAChangeAnOverviewSawBeforeItsAnswer() =
        test {
            backend.statuses[OTHER] = "wishlist"
            val page = left()
            repository.readGame(OTHER)
            val answer = CompletableDeferred<Unit>().also { backend.answerGates["DELETE"] = it }
            repository.removeFromWishlist(OTHER)
            runCurrent()
            page.revalidate()
            advanceUntilIdle()
            answer.complete(Unit)
            advanceUntilIdle()
            page.hide()
            page.revalidate()
            advanceUntilIdle()

            assertShowsAGameAddedElsewhere(page)
        }

    @Test
    fun aGameAddedElsewhereShowsAfterAChangeAndAnOverviewThatFailed() =
        test {
            backend.statuses[OTHER] = "wishlist"
            val page = left()
            repository.readGame(OTHER)
            repository.removeFromWishlist(OTHER)
            advanceUntilIdle()
            overviewFails = true
            page.revalidate()
            advanceUntilIdle()
            page.hide()
            overviewFails = false

            assertShowsAGameAddedElsewhere(page)
        }

    @Test
    fun aPageThatOpensOnAChangedLibraryReadsItsGamesOnce() =
        test {
            left()
            addedElsewhere()
            val before = reads(SHELF)

            val page = left(LibrarySection.Backlog)
            page.revalidate()
            advanceUntilIdle()

            assertEquals(before + 1, reads(SHELF))
        }

    @Test
    fun countsReadWhileAChangeWasSavedAreReadOnceMore() =
        test {
            val answer = CompletableDeferred<Unit>().also { backend.answerGates["GET $OVERVIEW"] = it }
            val page = LibraryViewModel(LibrarySection.All, repository).apply { load() }
            runCurrent()
            backend.answerGates.clear()
            repository.setStatus(GAME, LibraryStatus.Playing)
            // No time passes while the first read is held, so that it does not run into its limit and go again.
            runCurrent()
            answer.complete(Unit)
            advanceUntilIdle()

            assertEquals(
                1,
                page.state.value.summary
                    ?.collectionTotal,
            )
            assertEquals(2, reads(OVERVIEW))
        }

    /** The first overview is answered by the server at once and reaches the page only when the gate completes. */
    private fun holdTheOverviewsAnswer() =
        CompletableDeferred<Unit>().also { backend.answerGates["GET $OVERVIEW"] = it }

    private fun TestScope.openWhileTheOverviewIsSlow(): Pair<LibraryViewModel, CompletableDeferred<Unit>> {
        val slow = holdTheOverviewsAnswer()
        val page = LibraryViewModel(LibrarySection.All, repository).apply { load() }
        page.revalidate()
        runCurrent()
        backend.answerGates.clear()
        return page to slow
    }

    private suspend fun TestScope.changeHere(game: Long = GAME) {
        repository.readGame(game)
        repository.setStatus(game, LibraryStatus.Playing)
        runCurrent()
    }

    private fun TestScope.shownAgain(page: LibraryViewModel) {
        page.hide()
        page.revalidate()
        advanceUntilIdle()
    }

    @Test
    fun anOverviewOvertakenByAChangeDoesNotMarkTheGamesAsRead() =
        test {
            backend.statuses[GAME] = "backlog"
            val (page, slow) = openWhileTheOverviewIsSlow()
            backend.changedElsewhere(OTHER, "backlog")
            changeHere()
            slow.complete(Unit)
            advanceUntilIdle()

            shownAgain(page)

            assertEquals(listOf(GAME, OTHER), page.shownIds())
        }

    @Test
    fun aGameAddedHereWhileTheFirstOverviewWasSlowShowsOnReturn() =
        test {
            backend.statuses[OTHER] = "backlog"
            val (page, slow) = openWhileTheOverviewIsSlow()
            page.hide()
            changeHere()
            slow.complete(Unit)
            advanceUntilIdle()

            shownAgain(page)

            assertEquals(listOf(GAME, OTHER), page.shownIds())
        }

    @Test
    fun anOvertakenOverviewThatFailsLateDoesNotMarkTheGamesAsReadEither() =
        test {
            backend.statuses[GAME] = "backlog"
            overviewFails = true
            val (page, slow) = openWhileTheOverviewIsSlow()
            overviewFails = false
            backend.changedElsewhere(OTHER, "backlog")
            changeHere()
            overviewFails = true // The client repeats a failed read, and every repeat fails too.
            slow.complete(Unit)
            advanceUntilIdle()

            shownAgain(page)

            assertEquals(listOf(GAME, OTHER), page.shownIds())
        }

    @Test
    fun aListDoesNotTakeAnOvertakenOverviewAsItsGamesBeingRead() =
        test {
            addedElsewhere()
            val slow = holdTheOverviewsAnswer()
            val list = LibraryListViewModel(LIST, repository).apply { load() }
            list.revalidate()
            runCurrent()
            backend.answerGates.clear()
            addedElsewhere(game = OTHER)
            changeHere()
            slow.complete(Unit)
            advanceUntilIdle()

            list.hide()
            list.revalidate()
            advanceUntilIdle()

            assertEquals(listOf(GAME, OTHER), list.shownIds())
        }

    @Test
    fun anOverviewWithoutAValidatorReadsTheGamesAgainOnce() =
        test {
            backend.overviewHasValidator = false
            val page = left()
            val list = leftList()
            assertEquals(1, reads(SHELF), "the first show reads the games once")
            addedElsewhere()

            shownAgain(page)
            list.hide()
            list.revalidate()
            advanceUntilIdle()

            assertEquals(listOf(GAME), page.shownIds())
            assertEquals(listOf(GAME), list.shownIds())
            // One read of the games for one overview, and none without one.
            assertEquals(reads(OVERVIEW), reads(SHELF) + reads(LIST_GAMES))
        }

    @Test
    fun pagesThatLeftTheScreenReadNothingWhenTheAccountChanges() =
        test {
            addedElsewhere()
            val page = left()
            val list = leftList()
            val seen = backend.seen.size

            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()

            assertEquals(seen, backend.seen.size)
            assertEquals(emptyList(), page.shownIds())
            assertNull(page.state.value.summary)
            assertEquals(emptyList(), list.shownIds())

            page.revalidate()
            list.revalidate()
            advanceUntilIdle()

            assertEquals(listOf(GAME), page.shownIds())
            assertEquals(listOf(GAME), list.shownIds())
        }

    @Test
    fun aPageLeftAgainBeforeTheOverviewCameDoesNotReadTheGames() =
        test {
            val page = left()
            val before = reads(SHELF)
            addedElsewhere()
            val overview = CompletableDeferred<Unit>().also { backend.answerGates["GET $OVERVIEW"] = it }

            page.revalidate()
            runCurrent()
            page.hide()
            overview.complete(Unit)
            advanceUntilIdle()

            assertEquals(before, reads(SHELF))
        }

    @Test
    fun theNextAccountIsNotToldOfAFailureOfTheLastOne() =
        test {
            overviewFails = true
            val page = left()
            assertTrue(page.state.value.summaryFailed)

            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()

            assertFalse(page.state.value.summaryFailed)
        }
}
