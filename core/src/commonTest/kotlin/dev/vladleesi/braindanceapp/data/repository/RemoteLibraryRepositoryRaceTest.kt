// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val PLAYING = GameStanding.InCollection(LibraryStatus.Playing)

/**
 * An answer the server gave before a change, which reaches the repository after that change was confirmed, must not
 * undo it. The last intent is what the player sees and what the server ends with.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RemoteLibraryRepositoryRaceTest : RepositoryFixture() {
    private fun staleShelf() =
        Reply(
            HttpStatusCode.OK,
            """{"items":[{"igdb_game_id":$GAME,"status":"wishlist","added_at":"2026-12-01T00:00:00Z","version":1,""" +
                """"game":{"name":"Game $GAME","adult":false}}],"total":1,"next_cursor":null}""",
        )

    private fun staleListPage(listId: String) =
        Reply(
            HttpStatusCode.OK,
            """{"list":{"id":"$listId","name":"Co-op","description":null,"game_count":1,"deleted":false,""" +
                """"version":1,""" +
                """"created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z"},""" +
                """"items":[{"igdb_game_id":$GAME,"added_at":"2026-12-01T00:00:00Z","library_status":null,""" +
                """"game":{"name":"Game $GAME","adult":false}}],"total":1,"next_cursor":null}""",
        )

    @Test
    fun aGameReadThatLandsAfterAConfirmedWriteKeepsTheWrite() =
        test {
            known()
            time += 61.seconds
            // The server answers the re-read with the state before the write, and the answer is delayed past the write.
            backend.gates["GET v1/me/games/7"] = CompletableDeferred()
            backend.intercept = { call ->
                Reply(HttpStatusCode.OK, """{"entry":null,"list_ids":[]}""").takeIf { call.path == "v1/me/games/7" }
            }
            scope.launch { repository.readGame(GAME) }
            runCurrent()
            repository.setStatus(GAME, LibraryStatus.Playing)
            // Only the re-read is held. The write must reach the server and be confirmed first.
            val held = backend.gates.getValue("GET v1/me/games/7")
            backend.gates.remove("GET v1/me/games/7")
            advanceUntilIdle()
            assertEquals("playing", backend.statuses[GAME])
            assertEquals(PLAYING, record()?.standing, "after the write")
            held.complete(Unit)
            advanceUntilIdle()
            assertEquals(PLAYING, record()?.standing, "the late, older read replaced the confirmed write")
            assertEquals(1, backend.requestsLike("PATCH v1/me/library/7").size, "and nothing was sent again")
        }

    @Test
    fun aGameReadThatLandsWhileAChangeIsStillOnItsWayShowsTheIntentAndTellsWhereTheServerStands() =
        test {
            known()
            time += 61.seconds
            backend.gates["GET v1/me/games/7"] = CompletableDeferred()
            backend.intercept = { call ->
                when {
                    call.path == "v1/me/games/7" ->
                        Reply(
                            HttpStatusCode.OK,
                            """{"entry":{"status":"completed","added_at":"2026-12-01T00:00:00Z","version":1},""" +
                                """"list_ids":[]}""",
                        )
                    call.method == "PATCH" -> FakeLibraryBackend.error(HttpStatusCode.Conflict, "library_full")
                    else -> null
                }
            }
            scope.launch { repository.readGame(GAME) }
            runCurrent()
            val held = backend.gates.getValue("GET v1/me/games/7")
            backend.gates.remove("GET v1/me/games/7")
            backend.gates["PATCH v1/me/library/7"] = CompletableDeferred()
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            held.complete(Unit)
            runCurrent()
            assertEquals(PLAYING, record()?.standing, "the last intent shows while the read lands")
            backend.gates.getValue("PATCH v1/me/library/7").complete(Unit)
            backend.gates.clear()
            advanceUntilIdle()
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Completed),
                record()?.standing,
                "the refused change goes back to what the read found, which is where the server stands",
            )
        }

    @Test
    fun aShelfPageThatLandsAfterAConfirmedWriteDoesNotChangeTheGamesStanding() =
        test {
            known()
            val pageHeld = CompletableDeferred<Unit>()
            backend.intercept = { call -> staleShelf().takeIf { call.path == "v1/me/library" && call.method == "GET" } }
            backend.gates["GET v1/me/library"] = pageHeld
            var page: LibraryRead<LibraryPage<ShelfEntry>>? = null
            scope.launch {
                page =
                    repository.shelf(
                        ShelfRequest(wishlist = true, status = null, sort = LibrarySort.Added, null, null),
                    )
            }
            runCurrent()
            repository.setStatus(GAME, LibraryStatus.Playing)
            // Not advanceUntilIdle: with the page still held, virtual time would run out its timeout and retry it.
            runCurrent()
            assertEquals(PLAYING, record()?.standing, "after the write")
            assertEquals(null, page, "the page is still held")
            pageHeld.complete(Unit)
            advanceUntilIdle()
            assertIs<LibraryRead.Value<*>>(page, "the old page did land")
            assertEquals(PLAYING, record()?.standing, "the wishlist page, read before the write, moved the game back")
        }

    @Test
    fun aListPageThatLandsAfterAConfirmedWriteDoesNotChangeTheGamesStanding() =
        test {
            val listId = repository.createList("Co-op", null)
            advanceUntilIdle()
            known()
            backend.intercept = { call -> staleListPage(listId).takeIf { call.path == "v1/me/lists/$listId/games" } }
            val pageHeld = CompletableDeferred<Unit>()
            backend.gates["GET v1/me/lists/$listId/games"] = pageHeld
            var page: LibraryRead<ListGamesResult>? = null
            scope.launch { page = repository.listGames(ListRequest(listId, LibrarySort.Added, null, null)) }
            runCurrent()
            repository.setStatus(GAME, LibraryStatus.Playing)
            // Not advanceUntilIdle: with the page still held, virtual time would run out its timeout and retry it.
            runCurrent()
            assertEquals(PLAYING, record()?.standing, "after the write")
            assertEquals(null, page, "the page is still held")
            pageHeld.complete(Unit)
            advanceUntilIdle()
            assertIs<LibraryRead.Value<*>>(page, "the old page did land")
            assertEquals(PLAYING, record()?.standing, "the list page, read before the write, moved the game back")
        }

    @Test
    fun aGameReadThatLandsAfterALostAnswerWasSettledKeepsWhatTheServerSaid() =
        test {
            known()
            time += 61.seconds
            var answerStale = false
            backend.intercept = { call ->
                when {
                    call.method == "PATCH" -> {
                        // The change arrives, and its answer is lost. The check afterwards finds it on the server.
                        backend.statuses[GAME] = "playing"
                        throw FakeLibraryBackend.LostAnswer()
                    }
                    // The re-read is answered, late, with the state from before the change.
                    call.path == "v1/me/games/7" && answerStale ->
                        Reply(HttpStatusCode.OK, """{"entry":null,"list_ids":[]}""")
                    else -> null
                }
            }
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            // The client sends again after a lost answer, with pauses of virtual time. The re-read starts during the
            // first one, so it is held for less than the five seconds after which it would give up.
            advanceTimeBy(500.milliseconds)
            val held = CompletableDeferred<Unit>()
            backend.gates["GET v1/me/games/7"] = held
            var read: LibraryRead<GameRecord>? = null
            scope.launch { read = repository.readGame(GAME) }
            runCurrent()
            backend.gates.remove("GET v1/me/games/7")
            var steps = 0
            while (backend.requestsLike("GET v1/me/games/7").size < 3 && steps++ < 50) advanceTimeBy(100.milliseconds)
            runCurrent()
            val reads = backend.requestsLike("GET v1/me/games/7").size
            assertEquals(3, reads, "the first read, the held one, and the check")
            assertEquals(null, read, "the re-read is still held")
            assertEquals(PLAYING, record()?.standing, "settled from the server's own answer")
            answerStale = true
            held.complete(Unit)
            runCurrent()
            assertIs<LibraryRead.Value<*>>(read, "the old read did land")
            assertEquals(PLAYING, record()?.standing, "the old read replaced what the lost-answer check found")
        }

    @Test
    fun aReadThatStartsAfterTheWriteWasConfirmedIsTaken() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            // Another device moves the game on. A read made now must show it.
            backend.statuses[GAME] = "dropped"
            time += 61.seconds
            repository.readGame(GAME)
            advanceUntilIdle()
            assertEquals(GameStanding.InCollection(LibraryStatus.Dropped), record()?.standing)
        }

    /** The collection total and the Playing count, with another game already playing so no count sits at zero. */
    private fun collectionCounts() =
        repository.memory.value.summary
            ?.let { it.collectionTotal to it.counts[LibraryStatus.Playing] }

    private suspend fun TestScope.overviewWithAnotherGamePlaying() {
        backend.statuses[1L] = "playing"
        repository.refreshSummary()
        known()
    }

    @Test
    fun aGameReadAnsweredAfterTheServerAppliedAChangeStillOnItsWayDoesNotLoseACount() =
        test {
            overviewWithAnotherGamePlaying()
            time += 61.seconds
            assertEquals(1 to 1, collectionCounts(), "the overview counts the other game")
            // The change reaches the server, but its answer is held. A read made meanwhile finds it already applied.
            backend.answerGates["PATCH v1/me/library/7"] = CompletableDeferred()
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            assertEquals("playing", backend.statuses[GAME], "the server applied the change")
            scope.launch { repository.readGame(GAME) }
            runCurrent()
            assertEquals(2 to 2, collectionCounts(), "counted once while the answer is still on its way")
            backend.answerGates.getValue("PATCH v1/me/library/7").complete(Unit)
            advanceUntilIdle()
            assertEquals(PLAYING, record()?.standing)
            assertEquals(2 to 2, collectionCounts(), "the confirmed change did not count a second time")
            assertEquals(1, backend.requestsLike("GET v1/me/library/overview").size, "and nothing was read to fix it")
        }

    @Test
    fun aShelfPageAnsweredAfterTheServerAppliedAChangeStillOnItsWayDoesNotLoseACount() =
        test {
            overviewWithAnotherGamePlaying()
            assertEquals(1 to 1, collectionCounts(), "the overview counts the other game")
            backend.answerGates["PATCH v1/me/library/7"] = CompletableDeferred()
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            var page: LibraryRead<LibraryPage<ShelfEntry>>? = null
            scope.launch {
                page =
                    repository.shelf(
                        ShelfRequest(wishlist = false, status = null, sort = LibrarySort.Added, null, null),
                    )
            }
            runCurrent()
            assertIs<LibraryRead.Value<*>>(page, "the page showed the game as playing")
            assertEquals(2 to 2, collectionCounts(), "counted once while the answer is still on its way")
            backend.answerGates.getValue("PATCH v1/me/library/7").complete(Unit)
            advanceUntilIdle()
            assertEquals(2 to 2, collectionCounts(), "the confirmed change did not count a second time")
        }

    @Test
    fun aReadAnsweredBeforeAChangeWasAppliedLeavesTheCountToTheChange() =
        test {
            overviewWithAnotherGamePlaying()
            time += 61.seconds
            backend.gates["PATCH v1/me/library/7"] = CompletableDeferred()
            repository.setStatus(GAME, LibraryStatus.Playing)
            scope.launch { repository.readGame(GAME) }
            runCurrent()
            assertNull(backend.statuses[GAME], "the change is still held back")
            backend.gates.getValue("PATCH v1/me/library/7").complete(Unit)
            advanceUntilIdle()
            assertEquals(2 to 2, collectionCounts(), "counted once, by the change")
        }

    @Test
    fun aReadThatDiffersWithNoChangeOnItsWayNeverChangesTheOverviewCounts() =
        test {
            overviewWithAnotherGamePlaying()
            assertEquals(1 to 1, collectionCounts())
            // Another device moves the game, and nothing of ours is pending: the next overview read settles the counts.
            backend.statuses[GAME] = "playing"
            time += 61.seconds
            repository.readGame(GAME)
            advanceUntilIdle()
            assertEquals(PLAYING, record()?.standing, "the read is taken")
            assertEquals(1 to 1, collectionCounts(), "but the counts wait for the overview")
        }
}
