// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private val PLAYING = GameStanding.InCollection(LibraryStatus.Playing)

/**
 * Commands on a game this repository has not read yet wait for one read. Each runs with where the game stands after
 * the commands before it, not with where the server stood when the read was asked, so the last one issued is the one
 * that holds.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RemoteLibraryRepositoryUnreadGameTest : RepositoryFixture() {
    private val readRequest = "GET v1/me/games/7"

    /** Holds the one read of the game, so every command below is issued before it returns. */
    private suspend fun TestScope.holdTheRead(): CompletableDeferred<Unit> {
        val gate = CompletableDeferred<Unit>()
        backend.gates[readRequest] = gate
        return gate
    }

    private suspend fun TestScope.releaseTheRead(gate: CompletableDeferred<Unit>) {
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()
    }

    private fun writes() =
        backend.seen
            .filter { it.method != "GET" }
            .map { it.toString() }

    private suspend fun TestScope.listOnTheServer(): String {
        repository.refreshSummary()
        val id = repository.createList("Co-op nights", null)
        advanceUntilIdle()
        backend.seen.clear()
        return id
    }

    @Test
    fun removingAGameThenSettingItsStatusToWhereTheServerHasItKeepsTheStatus() =
        test {
            backend.statuses[GAME] = "playing"
            val gate = holdTheRead()
            repository.removeFromCollection(GAME)
            repository.setStatus(GAME, LibraryStatus.Playing)
            releaseTheRead(gate)
            assertEquals(PLAYING, record()?.standing, "the last intent is Playing")
            assertEquals("playing", backend.statuses[GAME])
            assertEquals(emptyList<String>(), writes(), "the removal was taken back before it was sent")
            assertEquals(1, backend.requestsLike(readRequest).size, "one read served both")
        }

    @Test
    fun settingAStatusThenRemovingTheGameLeavesItOutOfTheLibrary() =
        test {
            val gate = holdTheRead()
            repository.setStatus(GAME, LibraryStatus.Playing)
            repository.removeFromCollection(GAME)
            releaseTheRead(gate)
            assertEquals(GameStanding.NotInLibrary, record()?.standing, "the last intent is the removal")
            assertNull(backend.statuses[GAME])
            assertEquals(emptyList<String>(), writes(), "the game was never on the server, so nothing is sent")
        }

    @Test
    fun settingAStatusThenRemovingTheGameThatTheServerHasRemovesItThere() =
        test {
            backend.statuses[GAME] = "backlog"
            val gate = holdTheRead()
            repository.setStatus(GAME, LibraryStatus.Playing)
            repository.removeFromCollection(GAME)
            releaseTheRead(gate)
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
            assertNull(backend.statuses[GAME])
            assertEquals(listOf("DELETE v1/me/library/7"), writes())
        }

    @Test
    fun addingToAListThenRemovingTheGameFromItLeavesItOffTheList() =
        test {
            val id = listOnTheServer()
            val gate = holdTheRead()
            repository.setOnList(id, GAME, true)
            repository.setOnList(id, GAME, false)
            releaseTheRead(gate)
            assertEquals<Set<String>>(
                emptySet(),
                record()?.listIds.orEmpty().toSet(),
                "the last intent is off the list",
            )
            assertEquals<Set<Long>>(emptySet(), backend.members[id].orEmpty())
            assertEquals(emptyList<String>(), writes(), "the game was never on the list on the server")
        }

    @Test
    fun removingAGameFromAListThenAddingItBackKeepsItOnTheList() =
        test {
            val id = listOnTheServer()
            backend.members.getOrPut(id) { mutableSetOf() } += GAME
            val gate = holdTheRead()
            repository.setOnList(id, GAME, false)
            repository.setOnList(id, GAME, true)
            releaseTheRead(gate)
            assertEquals<Set<String>?>(setOf(id), record()?.listIds?.toSet(), "the last intent is on the list")
            assertEquals<Set<Long>?>(setOf(GAME), backend.members[id])
            assertEquals(emptyList<String>(), writes(), "the removal was taken back before it was sent")
        }

    @Test
    fun changingTheStatusThenRemovingItFromTheWishlistLeavesTheStatus() =
        test {
            backend.statuses[GAME] = "wishlist"
            val gate = holdTheRead()
            repository.setStatus(GAME, LibraryStatus.Playing)
            repository.removeFromWishlist(GAME)
            releaseTheRead(gate)
            assertEquals(PLAYING, record()?.standing, "it is no longer on the wishlist, so there is nothing to remove")
            assertEquals("playing", backend.statuses[GAME])
        }

    @Test
    fun removingFromTheWishlistThenWishingForItAgainKeepsItOnTheWishlist() =
        test {
            backend.statuses[GAME] = "wishlist"
            val gate = holdTheRead()
            repository.removeFromWishlist(GAME)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            releaseTheRead(gate)
            assertEquals(GameStanding.OnWishlist, record()?.standing)
            assertEquals("wishlist", backend.statuses[GAME])
            assertEquals(emptyList<String>(), writes())
        }

    @Test
    fun aMixOfCollectionAndWishlistCommandsEndsWithTheLastOne() =
        test {
            backend.statuses[GAME] = "playing"
            val gate = holdTheRead()
            repository.removeFromCollection(GAME)
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            repository.setStatus(GAME, LibraryStatus.Completed)
            repository.removeFromCollection(GAME)
            repository.setStatus(GAME, LibraryStatus.Playing)
            releaseTheRead(gate)
            assertEquals(PLAYING, record()?.standing)
            assertEquals("playing", backend.statuses[GAME])
            assertEquals(emptyList<String>(), writes(), "the server already had the last intent")
        }

    @Test
    fun aReadThatFailsFailsEveryCommandThatWaitedForItAndSendsNothing() =
        test {
            val id = listOnTheServer()
            backend.intercept = { call ->
                FakeLibraryBackend
                    .error(HttpStatusCode.InternalServerError, "internal")
                    .takeIf { call.path == "v1/me/games/7" }
            }
            val gate = holdTheRead()
            repository.setStatus(GAME, LibraryStatus.Playing)
            repository.removeFromCollection(GAME)
            repository.setOnList(id, GAME, true)
            releaseTheRead(gate)
            assertIs<LibraryNoticeContent.Failed>(noticeContent())
            assertNull(record(), "nothing was done to a game that could not be read")
            assertEquals(emptyList<String>(), writes(), "no write was sent")
            assertEquals(1, backend.requestsLike(readRequest).size, "the waiting commands shared the one read")

            backend.intercept = { null }
            backend.gates.remove(readRequest)
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(PLAYING, record()?.standing, "a command after the failure reads again and works")
            assertEquals(listOf("PATCH v1/me/library/7"), writes(), "and is sent once, not with the failed ones")
        }
}
