// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val GAME = 7L
private const val OTHER_GAME = 8L

/** What the repository sends, keeps, takes back, and says, with a fake backend that can lose answers and wait. */
@OptIn(ExperimentalCoroutinesApi::class)
class RemoteLibraryRepositoryTest {
    private val dispatcher = StandardTestDispatcher()
    private val backend = FakeLibraryBackend(dispatcher)
    private val session = MutableStateFlow<AuthState>(AuthState.SignedIn("ann"))
    private val time = TestTimeSource()
    private var sessionEndedCalls = 0
    private val scope = CoroutineScope(dispatcher + SupervisorJob())
    private val repository =
        RemoteLibraryRepository(
            remote = backend.remote,
            sessions = session,
            endSession = { sessionEndedCalls += 1 },
            scope = scope,
            timeSource = time,
            analytics = noAnalytics,
        )

    private fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                block()
            } finally {
                repository.close()
                scope.coroutineContext[Job]?.cancel()
            }
        }

    private suspend fun TestScope.settle() = advanceUntilIdle()

    private fun record(gameId: Long = GAME) = repository.memory.value.games[gameId]

    private fun noticeContent() = repository.notice.value?.content

    private suspend fun TestScope.known(gameId: Long = GAME) {
        repository.readGame(gameId)
        settle()
    }

    @Test
    fun aStatusPickShowsAtOnceSendsOnePatchAndPostsAnUndoableNotice() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Playing),
                record()?.standing,
                "shown before it is sent",
            )
            assertEquals(LibraryNoticeContent.AddedToStatus(LibraryStatus.Playing), noticeContent())
            assertTrue(repository.notice.value?.canUndo == true)
            settle()
            assertEquals(1, backend.requestsLike("PATCH v1/me/library/7").size)
            assertEquals(
                "playing",
                backend.seen
                    .last { it.method == "PATCH" }
                    .body
                    ?.get("status")
                    ?.toString()
                    ?.trim('"'),
            )
        }

    @Test
    fun movingFromTheWishlistSaysSoAndAGameIsNeverInBoth() =
        test {
            backend.statuses[GAME] = "wishlist"
            known()
            repository.setStatus(GAME, LibraryStatus.Backlog)
            assertEquals(LibraryNoticeContent.MovedFromWishlist(LibraryStatus.Backlog), noticeContent())
            settle()
            assertEquals(GameStanding.InCollection(LibraryStatus.Backlog), record()?.standing)
            assertEquals("backlog", backend.statuses[GAME])
            repository.setStatus(GAME, LibraryStatus.Wishlist)
            settle()
            assertEquals(GameStanding.OnWishlist, record()?.standing)
            assertEquals("wishlist", backend.statuses[GAME])
        }

    @Test
    fun pickingTheCurrentStatusSendsNothingAndSaysNothing() =
        test {
            backend.statuses[GAME] = "playing"
            known()
            val before = backend.seen.size
            repository.setStatus(GAME, LibraryStatus.Playing)
            settle()
            assertEquals(before, backend.seen.size)
            assertNull(repository.notice.value)
        }

    @Test
    fun rapidPicksKeepOneRequestInFlightAndSendAtMostTwo() =
        test {
            known()
            backend.gates["PATCH v1/me/library/7"] = CompletableDeferred()
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            repository.setStatus(GAME, LibraryStatus.Completed)
            repository.setStatus(GAME, LibraryStatus.Backlog)
            repository.setStatus(GAME, LibraryStatus.Dropped)
            runCurrent()
            assertEquals(1, backend.requestsLike("PATCH v1/me/library/7").size, "one in flight while the gate holds")
            assertEquals(GameStanding.InCollection(LibraryStatus.Dropped), record()?.standing, "shows the last intent")
            backend.gates.getValue("PATCH v1/me/library/7").complete(Unit)
            backend.gates.remove("PATCH v1/me/library/7")
            settle()
            assertEquals(2, backend.requestsLike("PATCH v1/me/library/7").size, "the first, and the last intent")
            assertEquals("dropped", backend.statuses[GAME], "the server ends in the last intent")
        }

    @Test
    fun aDefinitiveFailureTakesTheChangeBackAndSaysWhyWithTheLimitFromTheOverview() =
        test {
            repository.refreshSummary()
            known()
            backend.intercept =
                {
                    FakeLibraryBackend.error(HttpStatusCode.Conflict, "library_full").takeIf { _ ->
                        it.method == "PATCH"
                    }
                }
            repository.setStatus(GAME, LibraryStatus.Playing)
            settle()
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.LibraryFull(5000)), noticeContent())
            assertFalse(repository.notice.value?.canUndo == true)
        }

    @Test
    fun everyFailureCodeShowsItsOwnNoticeAndRevertsTheChange() =
        test {
            repository.refreshSummary()
            val cases =
                listOf(
                    HttpStatusCode.Conflict to "library_full" to LibraryFailure.LibraryFull(5000),
                    HttpStatusCode.NotFound to "game_not_found" to LibraryFailure.GameNotAddable,
                    HttpStatusCode.TooManyRequests to "rate_limited" to LibraryFailure.TooManyRequests,
                    HttpStatusCode.ServiceUnavailable to "games_unavailable" to LibraryFailure.Unavailable,
                    HttpStatusCode.ServiceUnavailable to "library_busy" to LibraryFailure.Unavailable,
                )
            for ((answer, expected) in cases) {
                val (status, code) = answer
                backend.statuses.clear()
                repository.undo(repository.notice.value?.id ?: 0)
                known(GAME + status.value)
                backend.intercept = { call -> FakeLibraryBackend.error(status, code).takeIf { call.method == "PATCH" } }
                repository.setStatus(GAME + status.value, LibraryStatus.Playing)
                settle()
                assertEquals(LibraryNoticeContent.Failed(expected), noticeContent(), code)
                assertEquals(GameStanding.NotInLibrary, record(GAME + status.value)?.standing, "$code reverts")
            }
        }

    @Test
    fun theListLimitCodesNameTheListAndTheLimitsFromTheOverview() =
        test {
            backend.listGamesTotal = 3000
            repository.refreshSummary()
            known()
            known(OTHER_GAME)
            val id = repository.createList("Co-op nights", null)
            settle()

            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.Conflict, "list_full").takeIf { call.method == "POST" }
            }
            repository.setOnList(id, GAME, true)
            settle()
            assertEquals(
                LibraryNoticeContent.Failed(LibraryFailure.ListFull("Co-op nights", 500)),
                noticeContent(),
                "list_full names the list and the games a list holds",
            )
            assertFalse(record()?.listIds?.contains(id) == true, "list_full takes the tick back")

            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.Conflict, "list_items_full").takeIf { call.method == "POST" }
            }
            repository.setOnList(id, OTHER_GAME, true)
            settle()
            assertEquals(
                LibraryNoticeContent.Failed(LibraryFailure.ListItemsFull(3000)),
                noticeContent(),
                "list_items_full gives what all lists hold",
            )
            assertFalse(record(OTHER_GAME)?.listIds?.contains(id) == true, "list_items_full takes the tick back")

            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.Conflict, "list_limit_reached").takeIf { call.method == "POST" }
            }
            val refused = repository.createList("One too many", null)
            settle()
            assertEquals(
                LibraryNoticeContent.Failed(LibraryFailure.ListLimit(50)),
                noticeContent(),
                "list_limit_reached gives the number of lists",
            )
            assertTrue(
                repository.memory.value.summary
                    ?.lists
                    ?.none { it.id == refused } == true,
                "the list that was refused is gone again",
            )
        }

    @Test
    fun aLostAnswerThatDidArriveIsSavedAndNothingIsSaid() =
        test {
            known()
            backend.intercept = { call ->
                if (call.method == "PATCH") {
                    backend.statuses[GAME] = "playing"
                    throw FakeLibraryBackend.LostAnswer()
                }
                null
            }
            repository.setStatus(GAME, LibraryStatus.Playing)
            settle()
            assertEquals(GameStanding.InCollection(LibraryStatus.Playing), record()?.standing)
            assertEquals(
                LibraryNoticeContent.AddedToStatus(LibraryStatus.Playing),
                noticeContent(),
                "only the success notice",
            )
            assertTrue(
                backend.requestsLike("GET v1/me/games/7").size >= 2,
                "the server was asked where the game stands",
            )
        }

    @Test
    fun aLostAnswerThatDidNotArriveRevertsToTheServersStateWithAnErrorNotice() =
        test {
            known()
            backend.intercept = { call -> if (call.method == "PATCH") throw FakeLibraryBackend.LostAnswer() else null }
            repository.setStatus(GAME, LibraryStatus.Playing)
            settle()
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Network), noticeContent())
        }

    @Test
    fun whenTheCheckAfterALostAnswerAlsoFailsTheGameIsReadAgainOnTheNextView() =
        test {
            known()
            backend.intercept = { call ->
                if (call.method == "PATCH" || call.path == "v1/me/games/7") {
                    throw FakeLibraryBackend.LostAnswer()
                } else {
                    null
                }
            }
            repository.setStatus(GAME, LibraryStatus.Playing)
            settle()
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Network), noticeContent())
            backend.intercept = { null }
            val reads = backend.requestsLike("GET v1/me/games/7").size
            repository.readGame(GAME)
            settle()
            assertEquals(
                reads + 1,
                backend.requestsLike("GET v1/me/games/7").size,
                "stale, so read again within a minute",
            )
        }

    @Test
    fun removingFromTheCollectionReadsTheFieldsFirstAndUndoBringsThemBack() =
        test {
            backend.statuses[GAME] = "completed"
            backend.fields[GAME] = mutableMapOf("rating" to JsonPrimitive("9"))
            known()
            repository.removeFromCollection(GAME)
            settle()
            val order = backend.seen.map { it.toString() }
            assertTrue(
                order.indexOf("GET v1/me/library/7") in 0 until order.indexOf("DELETE v1/me/library/7"),
                "$order",
            )
            assertEquals(LibraryNoticeContent.RemovedFromCollection, noticeContent())
            repository.undo(repository.notice.value!!.id)
            settle()
            val restore = backend.seen.last { it.method == "PATCH" }
            assertEquals(
                "completed",
                restore.body
                    ?.get("status")
                    ?.toString()
                    ?.trim('"'),
            )
            assertEquals("\"9\"", restore.body?.get("rating")?.toString(), "the rating comes back with the status")
            assertEquals(GameStanding.InCollection(LibraryStatus.Completed), record()?.standing)
        }

    @Test
    fun onlyTheLatestNoticeCanBeUndoneAndAnErrorNoticeMakesTheOlderOneInert() =
        test {
            known()
            known(OTHER_GAME)
            repository.setStatus(GAME, LibraryStatus.Playing)
            val older = repository.notice.value!!.id
            repository.setStatus(OTHER_GAME, LibraryStatus.Backlog)
            repository.undo(older)
            settle()
            assertEquals("playing", backend.statuses[GAME], "the older notice's Undo does nothing")
            backend.intercept =
                { call ->
                    FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate_limited").takeIf {
                        call.method ==
                            "PATCH"
                    }
                }
            repository.setStatus(OTHER_GAME, LibraryStatus.Dropped)
            settle()
            val failure = repository.notice.value!!
            assertFalse(failure.canUndo)
            repository.undo(failure.id)
            settle()
            assertEquals("backlog", backend.statuses[OTHER_GAME])
        }

    @Test
    fun undoStillWorksOnceTheScreenThatMadeTheChangeIsGone() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            settle()
            repository.undo(repository.notice.value!!.id)
            settle()
            assertNull(backend.statuses[GAME])
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
        }

    @Test
    fun endingTheSessionEmptiesMemoryCancelsQueuedWritesAndMakesUndoInert() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            settle()
            backend.gates["PATCH v1/me/library/7"] = CompletableDeferred()
            repository.setStatus(GAME, LibraryStatus.Completed)
            val noticeId = repository.notice.value!!.id
            runCurrent()
            repository.sessionEnded()
            assertEquals(LibraryMemory.Empty.copy(revision = repository.memory.value.revision), repository.memory.value)
            assertNull(repository.notice.value)
            backend.gates.getValue("PATCH v1/me/library/7").complete(Unit)
            backend.gates.clear()
            settle()
            repository.undo(noticeId)
            settle()
            assertEquals("playing", backend.statuses[GAME], "the queued write never reached the server")
            assertEquals(2, backend.requestsLike("PATCH v1/me/library/7").size.coerceAtMost(2))
        }

    @Test
    fun aWriteQueuedForOneAccountIsNeverSentOnceAnotherIsSignedIn() =
        test {
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            // The session changes between the intent and the send: the worker has not run yet.
            session.value = AuthState.SignedIn("bob")
            settle()
            assertTrue(backend.requestsLike("PATCH").isEmpty(), "nothing is sent for a session that has ended")
            assertNull(repository.memory.value.userId, "memory belongs to nobody after the change")
        }

    @Test
    fun aWriteChecksTheSignedInAccountRightBeforeItIsSentEvenWhenNothingToldTheRepositoryTheSessionChanged() =
        test {
            // The session flow never tells the repository about a change, so only the check before sending can stop it.
            val silent = SilentSession(AuthState.SignedIn("ann"))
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
            settle()
            own.setStatus(GAME, LibraryStatus.Playing)
            silent.current = AuthState.SignedIn("bob")
            settle()
            assertTrue(backend.requestsLike("PATCH").isEmpty(), "nothing is sent for an account that is gone")
            own.close()
        }

    @Test
    fun aReadThatStartedForAnotherAccountNeverFillsMemory() =
        test {
            backend.gates["GET v1/me/games/7"] = CompletableDeferred()
            var result: LibraryRead<GameRecord>? = null
            scope.launch { result = repository.readGame(GAME) }
            runCurrent()
            repository.sessionEnded()
            session.value = AuthState.SignedIn("bob")
            backend.gates.getValue("GET v1/me/games/7").complete(Unit)
            backend.gates.clear()
            settle()
            assertEquals(LibraryRead.Dropped, result)
            assertNull(record())
        }

    @Test
    fun theOverviewIsAskedForAgainWithItsEtagAndAGameIsReusedForAMinute() =
        test {
            repository.refreshSummary()
            backend.intercept =
                { call ->
                    if (call.path == "v1/me/library/overview") {
                        Reply(HttpStatusCode.NotModified, "", mapOf("ETag" to "\"s1\""))
                    } else {
                        null
                    }
                }
            repository.refreshSummary()
            assertEquals(2, backend.requestsLike("GET v1/me/library/overview").size)
            known()
            val reads = backend.requestsLike("GET v1/me/games/7").size
            time += 59.seconds
            repository.readGame(GAME)
            assertEquals(reads, backend.requestsLike("GET v1/me/games/7").size, "reused inside a minute")
            time += 2.seconds
            repository.readGame(GAME)
            settle()
            assertEquals(reads + 1, backend.requestsLike("GET v1/me/games/7").size)
        }

    @Test
    fun aListMadeInThePickerIsTickedOnlyAfterItExistsOnTheServer() =
        test {
            repository.refreshSummary()
            known()
            val id = repository.createList("Co-op nights", null)
            repository.setOnList(id, GAME, true)
            assertEquals(LibraryNoticeContent.AddedToList(id, "Co-op nights"), noticeContent())
            assertTrue(record()?.listIds?.contains(id) == true)
            settle()
            val order = backend.seen.map { it.toString() }.filter { "lists" in it }
            assertEquals("POST v1/me/lists", order.first())
            assertTrue(order.last().startsWith("POST v1/me/lists/$id/games"))
            assertEquals<Set<Long>?>(setOf(GAME), backend.members[id])
        }

    @Test
    fun deletingAListForGoodNeverCallsRestoreAndAFailureBringsTheListBack() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Temp", null)
            settle()
            backend.intercept =
                { call ->
                    FakeLibraryBackend.error(HttpStatusCode.ServiceUnavailable, "library_busy").takeIf {
                        call.method ==
                            "DELETE"
                    }
                }
            repository.deleteList(id)
            assertTrue(
                repository.memory.value.summary
                    ?.lists
                    ?.none { it.id == id } == true,
                "gone at once",
            )
            settle()
            assertTrue(
                repository.memory.value.summary
                    ?.lists
                    ?.any { it.id == id } == true,
                "back after the failure",
            )
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Unavailable), noticeContent())
            backend.intercept = { null }
            repository.deleteList(id)
            settle()
            assertTrue(backend.lists.isEmpty())
            assertTrue(backend.seen.none { "restore" in it.path }, "never asks for a restore")
            assertIs<LibraryNoticeContent.ListDeleted>(noticeContent())
            assertFalse(repository.notice.value?.canUndo == true, "deleting a list has no Undo")
        }

    @Test
    fun deletingAListTheServerNoLongerKnowsCountsAsDone() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Temp", null)
            settle()
            backend.lists.remove(id)
            repository.deleteList(id)
            settle()
            assertIs<LibraryNoticeContent.ListDeleted>(noticeContent())
            assertNotNull(repository.memory.value.summary)
        }

    @Test
    fun theCountsMoveWithAChangeAndSettleOnTheServersAnswer() =
        test {
            backend.statuses[1L] = "playing"
            repository.refreshSummary()
            known()
            repository.setStatus(GAME, LibraryStatus.Playing)
            assertEquals(
                2,
                repository.memory.value.summary
                    ?.counts
                    ?.get(LibraryStatus.Playing),
            )
            assertEquals(
                2,
                repository.memory.value.summary
                    ?.collectionTotal,
            )
            settle()
            assertEquals(
                2,
                repository.memory.value.summary
                    ?.counts
                    ?.get(LibraryStatus.Playing),
            )
        }
}

/** A session whose current value changes without ever telling a collector. */
private class SilentSession(
    var current: AuthState,
) : StateFlow<AuthState> {
    override val value: AuthState get() = current
    override val replayCache: List<AuthState> get() = listOf(current)

    override suspend fun collect(collector: FlowCollector<AuthState>): Nothing = awaitCancellation()
}
