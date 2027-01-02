// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val OTHER = 8L

/** What each failure code the backend answers does to a write and to a read, and who is told. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RemoteLibraryRepositoryFailureTest : RepositoryFixture() {
    private fun listIds() =
        repository.memory.value.summary
            ?.lists
            ?.map { it.id }
            .orEmpty()

    @Test
    fun aListThatIsGoneOnTheServerRevertsTheTickDropsTheListAndSaysSo() =
        test {
            repository.refreshSummary()
            known()
            val answers =
                listOf(
                    HttpStatusCode.NotFound to "list_not_found",
                    HttpStatusCode.Conflict to "list_deleted",
                )
            for ((status, code) in answers) {
                val id = repository.createList("List $code", null)
                advanceUntilIdle()
                backend.intercept = { call ->
                    FakeLibraryBackend.error(status, code).takeIf { call.method == "POST" && "/games" in call.path }
                }
                repository.setOnList(id, GAME, true)
                advanceUntilIdle()
                assertEquals(LibraryNoticeContent.Failed(LibraryFailure.ListGone), noticeContent(), code)
                assertFalse(record()?.listIds?.contains(id) == true, "$code takes the tick back")
                assertFalse(id in listIds(), "$code drops the list from memory")
                backend.intercept = { null }
            }
        }

    @Test
    fun aSaveOfAListThatIsGoneDropsTheListAndTellsTheFormSo() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Temp", null)
            advanceUntilIdle()
            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.Conflict, "list_deleted").takeIf { call.method == "PATCH" }
            }
            var told: ListSave? = null
            repository.saveList(id, ListHeader(id, "Temp", null, 0, false), ListDraft(name = "Renamed")) { told = it }
            advanceUntilIdle()
            assertEquals(ListSave.Gone, told)
            assertFalse(id in listIds())
        }

    @Test
    fun aReadThatIsNotFoundIsNotFoundAndNeverUnreadable() =
        test {
            val listId = repository.createList("Co-op", null)
            advanceUntilIdle()
            backend.intercept = { FakeLibraryBackend.error(HttpStatusCode.NotFound, "list_not_found") }
            assertEquals(
                LibraryRead.Failed(LibraryReadFailure.NotFound),
                repository.listGames(ListRequest(listId, LibrarySort.Added, null, null)),
                "a list that is not there",
            )
            assertEquals(
                LibraryRead.Failed(LibraryReadFailure.NotFound),
                repository.readGame(GAME),
                "a game that is not there",
            )
            assertEquals(
                LibraryRead.Failed(LibraryReadFailure.NotFound),
                repository.shelf(ShelfRequest(wishlist = false, status = null, sort = LibrarySort.Added, null, null)),
            )
        }

    @Test
    fun aDeletedListInAPageReadIsNotFoundToo() =
        test {
            val listId = repository.createList("Co-op", null)
            advanceUntilIdle()
            backend.intercept =
                {
                    Reply(
                        HttpStatusCode.OK,
                        """{"list":{"id":"$listId","name":"Co-op","description":null,"game_count":0,"deleted":true,""" +
                            """"version":1,"created_at":"2026-12-01T00:00:00Z",""" +
                            """"updated_at":"2026-12-01T00:00:00Z"},""" +
                            """"items":[],"total":0,"next_cursor":null}""",
                    )
                }
            assertEquals(
                LibraryRead.Failed(LibraryReadFailure.NotFound),
                repository.listGames(ListRequest(listId, LibrarySort.Added, null, null)),
            )
        }

    @Test
    fun aRefusedSessionOnAnyWriteEndsTheSessionAndRevertsQuietly() =
        test {
            repository.refreshSummary()
            known()
            val listId = repository.createList("Co-op", null)
            advanceUntilIdle()
            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.Unauthorized, "unauthorized").takeIf { call.method != "GET" }
            }

            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(1, sessionEndedCalls, "an entry write")
            assertEquals(GameStanding.NotInLibrary, record()?.standing)

            known(OTHER)
            repository.setOnList(listId, OTHER, true)
            advanceUntilIdle()
            assertEquals(2, sessionEndedCalls, "a list membership write")
            assertFalse(record(OTHER)?.listIds?.contains(listId) == true)

            repository.saveList(listId, ListHeader(listId, "Co-op", null, 0, false), ListDraft(name = "Renamed")) {}
            advanceUntilIdle()
            assertEquals(3, sessionEndedCalls, "a list write")
        }

    /** T7: a late 401 of work that began for another account ends nobody's session. */
    @Test
    fun aLateRefusalOfAnEarlierAccountsWriteEndsNoSession() =
        test {
            // A session that does not announce its change, so the work of ann is still on its way when bob shows.
            val silent = UnnotifiedSession(AuthState.SignedIn("ann"))
            val ended = mutableListOf<String>()
            val own =
                RemoteLibraryRepository(
                    backend.remote,
                    silent,
                    endSession = { ended += it },
                    scope = scope,
                    timeSource = time,
                    analytics = noAnalytics,
                )
            own.readGame(GAME)
            advanceUntilIdle()
            val answer = CompletableDeferred<Unit>()
            backend.answerGates[""] = answer
            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.Unauthorized, "unauthorized").takeIf { call.method != "GET" }
            }

            own.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            silent.current = AuthState.SignedIn("bob")
            answer.complete(Unit)
            advanceUntilIdle()

            assertEquals(emptyList(), ended, "bob's session is not ended by ann's late 401")
            own.close()
        }

    /** T7: a late 401 of work begun before the memory was emptied ends nothing, whoever is signed in after. */
    @Test
    fun aLateRefusalOfWorkBegunBeforeTheMemoryWasEmptiedEndsNoSession() =
        test {
            repository.refreshSummary()
            known()
            val answer = CompletableDeferred<Unit>()
            backend.answerGates[""] = answer
            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.Unauthorized, "unauthorized").takeIf { call.method != "GET" }
            }

            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            repository.sessionEnded()
            answer.complete(Unit)
            advanceUntilIdle()

            assertEquals(0, sessionEndedCalls, "the epoch of the work is over: $sessionEndedFor")
        }

    @Test
    fun aRefusalOfTheCurrentAccountsWriteEndsThatAccountsSession() =
        test {
            repository.refreshSummary()
            known()
            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.Unauthorized, "unauthorized").takeIf { call.method != "GET" }
            }

            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()

            assertEquals(
                listOf("ann"),
                sessionEndedFor,
                "the session that ended is named, so the ending can be bound to it",
            )
        }

    @Test
    fun aRefusedSessionOnAReadEndsTheSession() =
        test {
            backend.intercept = { FakeLibraryBackend.error(HttpStatusCode.Unauthorized, "unauthorized") }
            assertEquals(LibraryRead.Failed(LibraryReadFailure.SignedOut), repository.readGame(GAME))
            assertEquals(1, sessionEndedCalls)
        }

    @Test
    fun undoNeverAppliesAPlanMadeForAnotherAccount() =
        test {
            val silent = UnnotifiedSession(AuthState.SignedIn("ann"))
            val own =
                RemoteLibraryRepository(
                    backend.remote,
                    silent,
                    endSession = {},
                    scope = scope,
                    timeSource = time,
                    analytics = noAnalytics,
                )
            own.readGame(GAME)
            advanceUntilIdle()
            own.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            val noticeId = own.notice.value!!.id
            // The session changes and nothing tells the repository before the player presses Undo.
            silent.current = AuthState.SignedIn("bob")
            own.undo(noticeId)
            advanceUntilIdle()
            assertTrue(backend.requestsLike("DELETE").isEmpty(), "the plan of one account was sent for another")
            assertEquals("playing", backend.statuses[GAME])
            assertNull(own.notice.value)
            assertEquals("bob", own.memory.value.userId)
            own.close()
        }

    @Test
    fun signingOutAndBackInAsTheSameAccountStartsFromAnEmptyMemory() =
        test {
            repository.refreshSummary()
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            assertEquals(PLAYING_STANDING, record()?.standing)
            val reads = backend.requestsLike("GET v1/me/games/7").size
            session.value = AuthState.SignedOut
            advanceUntilIdle()
            session.value = AuthState.SignedIn("ann")
            advanceUntilIdle()
            assertNull(record(), "nothing of the first session is left")
            assertNull(repository.memory.value.summary)
            assertNull(repository.notice.value)
            repository.readGame(GAME)
            assertEquals(
                reads + 1,
                backend.requestsLike("GET v1/me/games/7").size,
                "the game is read again, not reused",
            )
        }

    private companion object {
        val PLAYING_STANDING = GameStanding.InCollection(LibraryStatus.Playing)
    }
}
