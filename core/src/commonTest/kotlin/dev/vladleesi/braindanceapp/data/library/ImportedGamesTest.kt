// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val UNREAD = 8L

/** What pages show after an import saved games beside them. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportedGamesTest : RepositoryFixture() {
    private val backlog = GameStanding.InCollection(LibraryStatus.Backlog)

    private fun saved(gameId: Long) = ImportRowResult(igdbGameId = gameId, result = "added", status = "backlog")

    private fun collectionTotal() =
        repository.memory.value.summary
            ?.collectionTotal

    private fun wishlistCount() =
        repository.memory.value.summary
            ?.wishlistCount

    private fun TestScope.startedByAnEndedSession(nextUser: String): RemoteLibraryRepository.ImportBatch {
        val ended = repository.importStarted(listOf(GAME))
        session.value = AuthState.SignedOut
        runCurrent()
        session.value = AuthState.SignedIn(nextUser)
        runCurrent()
        return ended
    }

    @Test
    fun theAnswerOfABatchOfAnEndedSessionChangesNothing() =
        test {
            listOf("bob", "bob").forEach { next ->
                val ended = startedByAnEndedSession(next)
                repository.refreshSummary()
                val current = repository.importStarted(listOf(GAME))
                val revision = repository.memory.value.importRevision
                val requests = backend.seen.size

                repository.noteImported(ended, listOf(saved(GAME)))
                advanceUntilIdle()

                assertEquals(revision, repository.memory.value.importRevision)
                assertEquals(requests, backend.seen.size)
                assertNull(record())

                repository.noteImported(current, listOf(saved(GAME)))
                advanceUntilIdle()
                assertEquals(revision + 1, repository.memory.value.importRevision, "the batch still on its way")
            }
        }

    @Test
    fun theLogHeldForAGameTheImportAnsweredForIsDropped() =
        test {
            backend.statuses[GAME] = "backlog"
            backend.fields[GAME] = mutableMapOf("rating" to JsonPrimitive("love"))
            known()
            repository.readEntryForLog(GAME)
            assertEquals("love", record()?.log?.rating)

            val batch = repository.importStarted(listOf(GAME))
            repository.noteImported(batch, listOf(ImportRowResult(GAME, result = "updated", status = "backlog")))

            // An import that replaces what a file says may have changed every field of it.
            assertNull(record()?.log)
        }

    @Test
    fun aRefusedBatchIsNoLongerWaitedFor() =
        test {
            backend.statuses[GAME] = "backlog"
            repository.refreshSummary()
            known()
            val batch = repository.importStarted(listOf(UNREAD))
            val answer = CompletableDeferred<Unit>().also { backend.answerGates["PATCH"] = it }
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            backgroundScope.launch { repository.refreshSummary() }
            runCurrent()
            answer.complete(Unit)
            advanceUntilIdle()
            val reads = backend.requestsLike("GET v1/me/library/overview").size

            repository.noteImported(batch)
            advanceUntilIdle()

            assertEquals(reads + 1, backend.requestsLike("GET v1/me/library/overview").size)
        }

    @Test
    fun readsThatStartedBeforeTheImportNeverShowTheOldState() =
        test {
            repository.refreshSummary()
            known()
            val gates =
                listOf("GET v1/me/library/overview", "GET v1/me/games/$UNREAD", "GET v1/me/library?")
                    .map { prefix -> CompletableDeferred<Unit>().also { backend.answerGates[prefix] = it } }
            val overview = async { repository.refreshSummary() }
            val game = async { repository.readGame(UNREAD) }
            val shelf = ShelfRequest(wishlist = false, status = null, sort = LibrarySort.Added, null, null)
            val page = async { repository.shelf(shelf) }
            runCurrent()

            backend.statuses[GAME] = "backlog"
            backend.statuses[UNREAD] = "backlog"
            repository.noteImported(repository.importStarted(listOf(GAME, UNREAD)), listOf(saved(GAME), saved(UNREAD)))
            assertEquals(backlog, record()?.standing, "a held game shows the import at once")
            gates.reversed().forEach {
                backend.answerGates.values.remove(it)
                it.complete(Unit)
            }
            advanceUntilIdle()
            listOf(overview, game, page).forEach { it.await() }

            assertEquals(backlog, record()?.standing)
            assertEquals(backlog, record(UNREAD)?.standing, "the open game page is not left without an answer")
            repository.refreshSummary()
            assertEquals(2, collectionTotal())
        }

    @Test
    fun aGameReadFromBeforeTheImportThatArrivesLastChangesNothing() =
        test {
            val gate = CompletableDeferred<Unit>().also { backend.answerGates["GET v1/me/games/$UNREAD"] = it }
            val late = async { repository.readGame(UNREAD) }
            runCurrent()
            backend.answerGates.clear()
            backend.statuses[UNREAD] = "backlog"

            repository.noteImported(repository.importStarted(listOf(UNREAD)), listOf(saved(UNREAD)))
            // Not to the end of all waits: the held read would time out.
            runCurrent()
            gate.complete(Unit)
            late.await()

            assertEquals(backlog, record(UNREAD)?.standing)
        }

    @Test
    fun theCountsAskedAfterTheImportDoNotJoinAReadFromBeforeIt() =
        test {
            repository.refreshSummary()
            val gate = CompletableDeferred<Unit>().also { backend.answerGates["GET v1/me/library/overview"] = it }
            val before = async { repository.refreshSummary() }
            runCurrent()
            backend.answerGates.clear()
            backend.statuses[GAME] = "backlog"
            backend.etag += 1

            repository.noteImported(repository.importStarted(listOf(GAME)), listOf(saved(GAME)))
            val after = async { repository.refreshSummary() }
            runCurrent()

            assertEquals(1, collectionTotal())
            gate.complete(Unit)
            before.await()
            after.await()
        }

    @Test
    fun anUncertainGameShowsAsBeforeAndIsReadAgain() =
        test {
            known()
            val told = repository.memory.value.importRevision
            backend.statuses[GAME] = "backlog"

            repository.noteImported(repository.importStarted(listOf(GAME)), answerLost = true)

            assertEquals(GameStanding.NotInLibrary, record()?.standing)
            assertEquals(told + 1, repository.memory.value.importRevision, "open pages check the overview")
            known()
            assertEquals(backlog, record()?.standing)
        }

    @Test
    fun aChangeOfThePlayerOnItsWaySurvivesTheImport() =
        test {
            val playing = GameStanding.InCollection(LibraryStatus.Playing)
            backend.statuses[GAME] = "paused"
            known()
            val gate = CompletableDeferred<Unit>().also { backend.gates["PATCH"] = it }
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()

            // The import found the game in the collection as it was before this change.
            val found = ImportRowResult(GAME, result = "unchanged", status = "paused")
            repository.noteImported(repository.importStarted(listOf(GAME)), listOf(found))
            assertEquals(playing, record()?.standing, "while the change is on its way")
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(2, backend.requestsLike("GET v1/me/games/$GAME").size, "read again once the change ended")
            assertEquals(playing, record()?.standing)
            assertEquals("playing", backend.statuses[GAME])
        }

    @Test
    fun aRefusedChangeIsNotCountedBesideTheImport() =
        test {
            val playing = GameStanding.InCollection(LibraryStatus.Playing)
            backend.statuses[GAME] = "wishlist"
            repository.refreshSummary()
            known()
            val change = CompletableDeferred<Unit>().also { backend.gates["PATCH"] = it }
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()

            // The import writes first, so the change finds another version.
            backend.changedElsewhere(GAME, "backlog")
            backend.etag += 1
            val read = CompletableDeferred<Unit>().also { backend.answerGates["GET v1/me/games/$GAME"] = it }
            repository.noteImported(repository.importStarted(listOf(GAME)), listOf(saved(GAME)))
            assertEquals(playing, record()?.standing, "the change stays on the screen")
            val overview = async { repository.refreshSummary() }
            runCurrent()
            read.complete(Unit)
            runCurrent()
            change.complete(Unit)
            advanceUntilIdle()
            overview.await()

            // Read no further: the server would answer that the overview has not changed.
            assertEquals(backlog, record()?.standing)
            assertEquals(1 to 0, collectionTotal() to wishlistCount())
        }

    @Test
    fun aChangeThatSucceedsIsNotCountedBesideTheImport() =
        test {
            val playing = GameStanding.InCollection(LibraryStatus.Playing)
            backend.statuses[GAME] = "wishlist"
            repository.refreshSummary()
            known()
            // The server saved the change first, and its answer is late.
            val change = CompletableDeferred<Unit>().also { backend.answerGates["PATCH"] = it }
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()

            val read = CompletableDeferred<Unit>().also { backend.answerGates["GET v1/me/games/$GAME"] = it }
            val found = ImportRowResult(GAME, result = "unchanged", status = "playing")
            repository.noteImported(repository.importStarted(listOf(GAME)), listOf(found))
            val overview = async { repository.refreshSummary() }
            runCurrent()
            change.complete(Unit)
            runCurrent()
            read.complete(Unit)
            advanceUntilIdle()
            overview.await()

            assertEquals(playing, record()?.standing)
            assertEquals(1 to 0, collectionTotal() to wishlistCount())
        }

    @Test
    fun aGameChangedWhileTheBatchWasOnItsWayIsReadAgain() =
        test {
            known()
            val batch = repository.importStarted(listOf(GAME))
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            // The import's write reached the server after the player's, so neither answer here says where it stands.
            backend.statuses[GAME] = "dropped"

            repository.noteImported(batch, listOf(saved(GAME)))
            assertEquals(GameStanding.InCollection(LibraryStatus.Playing), record()?.standing)
            advanceUntilIdle()

            assertEquals(GameStanding.InCollection(LibraryStatus.Dropped), record()?.standing)
        }
}
