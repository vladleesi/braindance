// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val WAITING = 8L
private const val PLAYED = 9L
private const val OVERVIEW = "GET v1/me/library/overview"

/**
 * A change of the player to a game that a batch of an import holds. The server takes the two writes in either order,
 * and their answers come in either order. The game and every count must end as the server holds them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportBesideChangesTest : RepositoryFixture() {
    private enum class Change { Saved, Refused, Removal }

    private var onItsWay: RemoteLibraryRepository.ImportBatch? = null

    private fun batchGoes(vararg games: Long = longArrayOf(GAME)) {
        onItsWay = repository.importStarted(games.toList())
    }

    private fun batchAnswers(vararg rows: ImportRowResult) =
        repository.noteImported(checkNotNull(onItsWay), rows.toList())

    /** What the server does with a game of the batch: adds a missing one, moves a wished one, else leaves it. */
    private fun importWrites(gameId: Long = GAME): ImportRowResult {
        val result =
            when (backend.statuses[gameId]) {
                null -> "added"
                "wishlist" -> "moved"
                else -> "unchanged"
            }
        if (result != "unchanged") backend.changedElsewhere(gameId, "backlog")
        return ImportRowResult(gameId, result = result, status = backend.statuses[gameId])
    }

    private suspend fun TestScope.library(game: String?) {
        game?.let { backend.statuses[GAME] = it }
        backend.statuses[WAITING] = "backlog"
        backend.statuses[PLAYED] = "playing"
        repository.refreshSummary()
        runCurrent()
    }

    private fun assertAsTheServerHoldsIt() {
        assertEquals(GameStanding.ofApiName(backend.statuses[GAME]), record()?.standing)
        assertCountsAsTheServerHoldsThem()
        // A validator from before could have the server say that nothing changed, and keep a wrong count.
        assertNull(backend.requestsLike(OVERVIEW).last().ifNoneMatch)
    }

    private fun assertCountsAsTheServerHoldsThem() {
        val summary = checkNotNull(repository.memory.value.summary)
        val collection = backend.statuses.values.filter { it != "wishlist" }
        assertEquals(collection.size, summary.collectionTotal, "the collection")
        assertEquals(backend.statuses.size - collection.size, summary.wishlistCount, "the wishlist")
        for (status in LibraryStatus.entries - LibraryStatus.Wishlist) {
            assertEquals(collection.count { it == status.apiName }, summary.counts[status] ?: 0, status.name)
        }
    }

    private fun bothHappen(
        change: Change,
        importWritesFirst: Boolean,
        importAnswersFirst: Boolean,
    ) = test {
        library(game = "wishlist")
        // A player whose change follows the import's write has seen that write, apart from the one that is refused.
        val readsBefore = !importWritesFirst || change == Change.Refused
        if (readsBefore) known()
        batchGoes()
        val early = if (importWritesFirst) importWrites() else null
        if (!readsBefore) known()
        // Another device changes the game first, so the server refuses the player's change.
        if (!importWritesFirst && change == Change.Refused) backend.changedElsewhere(GAME, "paused")

        val method = if (change == Change.Removal) "DELETE" else "PATCH"
        val answer = CompletableDeferred<Unit>().also { backend.answerGates[method] = it }
        when {
            change != Change.Removal -> repository.setStatus(GAME, LibraryStatus.Playing)
            record()?.standing == GameStanding.OnWishlist -> repository.removeFromWishlist(GAME)
            else -> repository.removeFromCollection(GAME)
        }
        runCurrent()
        val row = early ?: importWrites()

        val changeAnswers = {
            backend.answerGates.clear()
            answer.complete(Unit)
        }
        if (importAnswersFirst) {
            batchAnswers(row)
            runCurrent()
            changeAnswers()
        } else {
            changeAnswers()
            runCurrent()
            batchAnswers(row)
        }
        advanceUntilIdle()

        assertAsTheServerHoldsIt()
    }

    @Test
    fun savedChangeThenImportWithTheImportAnsweringFirst() = bothHappen(Change.Saved, false, true)

    @Test
    fun savedChangeThenImportWithTheChangeAnsweringFirst() = bothHappen(Change.Saved, false, false)

    @Test
    fun importThenSavedChangeWithTheImportAnsweringFirst() = bothHappen(Change.Saved, true, true)

    @Test
    fun importThenSavedChangeWithTheChangeAnsweringFirst() = bothHappen(Change.Saved, true, false)

    @Test
    fun refusedChangeThenImportWithTheImportAnsweringFirst() = bothHappen(Change.Refused, false, true)

    @Test
    fun refusedChangeThenImportWithTheChangeAnsweringFirst() = bothHappen(Change.Refused, false, false)

    @Test
    fun importThenRefusedChangeWithTheImportAnsweringFirst() = bothHappen(Change.Refused, true, true)

    @Test
    fun importThenRefusedChangeWithTheChangeAnsweringFirst() = bothHappen(Change.Refused, true, false)

    @Test
    fun removalThenImportWithTheImportAnsweringFirst() = bothHappen(Change.Removal, false, true)

    @Test
    fun removalThenImportWithTheChangeAnsweringFirst() = bothHappen(Change.Removal, false, false)

    @Test
    fun importThenRemovalWithTheImportAnsweringFirst() = bothHappen(Change.Removal, true, true)

    @Test
    fun importThenRemovalWithTheChangeAnsweringFirst() = bothHappen(Change.Removal, true, false)

    /**
     * The batch added the game, the player then changed it, and the overview the pages read after the batch already has
     * both. Returns the gate that holds the answer to the change.
     */
    private suspend fun TestScope.overviewHasTheChange(): CompletableDeferred<Unit> {
        library(game = null)
        batchGoes()
        val row = importWrites()
        known()
        val answer = CompletableDeferred<Unit>().also { backend.answerGates["PATCH"] = it }
        repository.setStatus(GAME, LibraryStatus.Playing)
        runCurrent()
        batchAnswers(row)
        async { repository.refreshSummary() }
        runCurrent()
        return answer
    }

    @Test
    fun anOverviewThatHasTheChangeAlreadyIsNotCountedAgain() =
        test {
            val answer = overviewHasTheChange()
            assertCountsAsTheServerHoldsThem()

            async { repository.shelf(ShelfRequest(wishlist = false, status = null, LibrarySort.Added, null, null)) }
            runCurrent()
            assertCountsAsTheServerHoldsThem()

            answer.complete(Unit)
            advanceUntilIdle()
            assertAsTheServerHoldsIt()
        }

    @Test
    fun theAnswerOfTheChangeAddsNothingToAnOverviewThatHasIt() =
        test {
            val answer = overviewHasTheChange()
            val reread = CompletableDeferred<Unit>().also { backend.answerGates[OVERVIEW] = it }

            answer.complete(Unit)
            runCurrent()
            assertCountsAsTheServerHoldsThem()

            backend.answerGates.clear()
            reread.complete(Unit)
            advanceUntilIdle()
            assertAsTheServerHoldsIt()
        }

    @Test
    fun gamesThatSettleTogetherAreReadWithOneOverview() =
        test {
            library(game = "wishlist")
            known()
            known(WAITING)
            batchGoes(GAME, WAITING)
            repository.setStatus(GAME, LibraryStatus.Playing)
            repository.setStatus(WAITING, LibraryStatus.Completed)
            val before = backend.requestsLike(OVERVIEW).size
            advanceUntilIdle()
            assertEquals(before, backend.requestsLike(OVERVIEW).size, "not while the batch is still on its way")

            batchAnswers(importWrites(), importWrites(WAITING))
            advanceUntilIdle()

            assertEquals(before + 1, backend.requestsLike(OVERVIEW).size, "once, when the last change ended")
            assertAsTheServerHoldsIt()
        }

    @Test
    fun aListChangeDuringTheImportIsReadFromTheServerToo() =
        test {
            library(game = "wishlist")
            val list = repository.createList("Couch", null)
            advanceUntilIdle()
            known()
            batchGoes()
            repository.setOnList(list, GAME, onList = true)
            advanceUntilIdle()
            val before = backend.requestsLike(OVERVIEW).size

            batchAnswers(importWrites())
            advanceUntilIdle()

            assertEquals(before + 1, backend.requestsLike(OVERVIEW).size)
            val shown = checkNotNull(repository.memory.value.summary).lists.single()
            assertEquals(1, shown.gameCount)
            assertAsTheServerHoldsIt()
        }

    @Test
    fun theNextAccountCountsItsOwnChangeAtOnce() =
        test {
            library(game = null)
            batchGoes()
            session.value = AuthState.SignedIn("bob")
            runCurrent()
            library(game = "wishlist")
            known()
            val answer = CompletableDeferred<Unit>().also { backend.gates["PATCH"] = it }

            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()

            val summary = checkNotNull(repository.memory.value.summary)
            assertEquals(3 to 0, summary.collectionTotal to summary.wishlistCount)
            answer.complete(Unit)
            advanceUntilIdle()
        }
}
