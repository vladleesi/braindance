// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.loggedText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val OTHER = 8L

@OptIn(ExperimentalCoroutinesApi::class)
internal class RemoteGameLogsTest : RepositoryFixture() {
    private val logs = RemoteGameLogs(repository)

    private val storedFields =
        mapOf(
            "rating" to JsonPrimitive("like"),
            "hours" to JsonPrimitive(12.5),
            "platform_id" to JsonPrimitive(6),
            "started_on" to JsonPrimitive("2026-10-01"),
            "finished_on" to JsonPrimitive("2026-10-09"),
            "notes" to JsonPrimitive("Act two"),
            "edition_id" to JsonPrimitive(11),
            "all_achievements" to JsonPrimitive(true),
        )
    private val storedCopy = Json.parseToJsonElement("""{"kind":"digital","places":["steam"]}""").jsonObject

    private fun stored(gameId: Long = GAME) {
        backend.statuses[gameId] = "playing"
        backend.fields[gameId] = storedFields.toMutableMap()
        backend.copies[gameId] = storedCopy
    }

    private fun entryRequests() = backend.seen.filter { it.path == "v1/me/library/$GAME" }

    private suspend fun TestScope.read(gameId: Long = GAME): LogRead {
        val read = async { logs.read(gameId) }
        advanceUntilIdle()
        return read.await()
    }

    private suspend fun TestScope.save(
        change: LibraryEntryChange,
        version: Long,
    ): LogSave {
        val saved = async { logs.save(GAME, change, draftAt(version)) }
        advanceUntilIdle()
        return saved.await()
    }

    /** The web sends the version the editor read and nothing else of it. */
    private fun draftAt(version: Long) = GameLogDraft(GameLog(version))

    private suspend fun TestScope.found(): GameLog = assertIs<LogRead.Found>(read()).log

    private val loved = LibraryEntryChange(rating = JsonPrimitive("love"))

    @Test
    fun readingGivesEveryFieldOfTheEntryWithItsVersion() =
        test {
            stored()

            val log = found()

            assertEquals(
                GameLog(
                    version = backend.versionOf(GAME)!!,
                    status = LibraryStatus.Playing,
                    rating = "like",
                    hours = 12.5,
                    platformId = 6,
                    startedOn = "2026-10-01",
                    finishedOn = "2026-10-09",
                    notes = "Act two",
                    copy = OwnedCopy("digital", listOf("steam")),
                    editionId = 11,
                    allAchievements = true,
                ),
                log,
            )
            assertEquals(1, entryRequests().size, "one read")
        }

    @Test
    fun theStandingsReadCarriesWhatTheLineShows() =
        test {
            stored()

            known()

            assertEquals(LogSummary("like", 12.5, 6), record()?.log)
        }

    @Test
    fun aPickedStatusKeepsWhatTheLineShows() =
        test {
            stored()
            known()

            val answer = CompletableDeferred<Unit>()
            backend.answerGates["PATCH"] = answer

            repository.setStatus(GAME, LibraryStatus.Completed)
            runCurrent()
            assertEquals(GameStanding.InCollection(LibraryStatus.Completed), record()?.standing)
            assertEquals(LogSummary("like", 12.5, 6), record()?.log, "while the pick is on its way")
            answer.complete(Unit)
            advanceUntilIdle()

            assertEquals(GameStanding.InCollection(LibraryStatus.Completed), record()?.standing)
            assertEquals(LogSummary("like", 12.5, 6), record()?.log)
        }

    @Test
    fun aReadShowsWhatAnotherDeviceWroteSinceTheStandingWasRead() =
        test {
            stored()
            known()
            backend.fields[GAME]?.set("rating", JsonPrimitive("mixed"))
            backend.changedElsewhere(GAME, "completed")

            read()

            assertEquals(GameStanding.InCollection(LibraryStatus.Completed), record()?.standing)
            assertEquals("mixed", record()?.log?.rating)
        }

    @Test
    fun aGameRemovedElsewhereIsGone() =
        test {
            stored()
            known()
            backend.removedElsewhere(GAME)

            assertEquals(LogRead.Gone, read())
            assertEquals(GameStanding.NotInLibrary, record()?.standing)
        }

    @Test
    fun aFailedReadSaysWhy() =
        test {
            val answers =
                listOf(
                    HttpStatusCode.TooManyRequests to LogProblem.TooManyRequests,
                    HttpStatusCode.ServiceUnavailable to LogProblem.Unavailable,
                )
            for ((status, problem) in answers) {
                backend.intercept = { FakeLibraryBackend.error(status, "busy") }

                assertEquals(LogRead.Failed(problem), read(), "$status")
            }
            backend.intercept = { throw FakeLibraryBackend.LostAnswer() }
            assertEquals(LogRead.Failed(LogProblem.Network), read())
        }

    @Test
    fun aRefusedTokenEndsTheSessionAndShowsNothing() =
        test {
            backend.intercept = { FakeLibraryBackend.error(HttpStatusCode.Unauthorized, "unauthorized") }

            assertEquals(LogRead.Dropped, read())
            assertEquals(listOf("ann"), sessionEndedFor)
        }

    @Test
    fun aSaveSendsTheFieldsWithTheVersionReadAndTouchesNoOtherEntry() =
        test {
            stored()
            stored(OTHER)
            known()
            val version = found().version

            assertEquals(LogSave.Saved, save(loved, version))

            val patch = backend.requestsLike("PATCH").single()
            assertEquals("v1/me/library/$GAME", patch.path)
            assertEquals("\"$version\"", patch.ifMatch)
            assertEquals(setOf("rating"), patch.body?.keys)
            assertEquals("love", record()?.log?.rating)
            assertEquals(JsonPrimitive("like"), backend.fields[OTHER]?.get("rating"), "the other entry")
            assertTrue(analytics.reported.isEmpty(), "a save of the log counts nothing")
        }

    @Test
    fun aSavedStatusMovesTheGameAndItsCounts() =
        test {
            stored()
            known()
            repository.refreshSummary()
            val version = found().version

            save(LibraryEntryChange(status = JsonPrimitive("completed")), version)

            assertEquals(GameStanding.InCollection(LibraryStatus.Completed), record()?.standing)
            val counts =
                repository.memory.value.summary
                    ?.counts
            assertEquals(1, counts?.get(LibraryStatus.Completed))
            assertEquals(0, counts?.get(LibraryStatus.Playing))
        }

    @Test
    fun aChangedEntryIsNotOverwritten() =
        test {
            stored()
            val version = found().version
            backend.changedElsewhere(GAME, "completed")

            assertEquals(LogSave.Failed(LogProblem.ChangedElsewhere), save(loved, version))
            assertEquals(JsonPrimitive("like"), backend.fields[GAME]?.get("rating"))
        }

    @Test
    fun arefusalSaysWhatWasRefused() =
        test {
            stored()
            val version = found().version
            val answers =
                listOf(
                    "invalid_dates" to LogProblem.FinishBeforeStart,
                    "unknown_field" to LogProblem.OlderServer,
                    "invalid_notes" to LogProblem.Refused,
                )
            for ((code, problem) in answers) {
                backend.intercept = { FakeLibraryBackend.error(HttpStatusCode.BadRequest, code) }

                assertEquals(LogSave.Failed(problem), save(loved, version), code)
            }
        }

    @Test
    fun aLostAnswerIsNoAnswer() =
        test {
            stored()
            val version = found().version
            backend.intercept = { if (it.method == "PATCH") throw FakeLibraryBackend.LostAnswer() else null }

            assertEquals(LogSave.Failed(LogProblem.Network), save(loved, version))
        }

    @Test
    fun aSaveIsSentOnceSoThatALaterRefusalCannotHideThatItArrived() =
        test {
            stored()
            val version = found().version
            backend.loseAnswerOnce += "PATCH"
            // Anything sent after the first attempt is refused, as a rate limit would.
            backend.intercept = {
                val again = it.method == "PATCH" && backend.requestsLike("PATCH").size > 1
                if (again) FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate_limited") else null
            }

            assertEquals(LogSave.Failed(LogProblem.Network), save(loved, version))
            assertEquals(1, backend.requestsLike("PATCH").size)
        }

    @Test
    fun aServerErrorOnASaveIsGivenOnceAsUnavailable() =
        test {
            stored()
            val version = found().version
            for (status in listOf(HttpStatusCode.ServiceUnavailable, HttpStatusCode.InternalServerError)) {
                backend.seen.clear()
                backend.intercept = { FakeLibraryBackend.error(status, "unavailable") }

                assertEquals(LogSave.Failed(LogProblem.Unavailable), save(loved, version), "$status")
                assertEquals(1, backend.requestsLike("PATCH").size, "$status: sent once")
            }
        }

    @Test
    fun aCheckThatCannotBeReadIsLoggedWithoutItsText() =
        test {
            stored()
            known()
            backend.intercept = {
                if (it.method == "GET") {
                    Reply(HttpStatusCode.OK, """{"notes":"my secret note" cut""")
                } else {
                    throw FakeLibraryBackend.LostAnswer()
                }
            }

            val logged =
                loggedText {
                    repository.setStatus(GAME, LibraryStatus.Completed)
                    advanceUntilIdle()
                }

            assertTrue(logged.isNotEmpty())
            assertEquals(emptyList(), logged.filter { "secret" in it })
        }

    @Test
    fun anAnswerForAnAccountThatLeftChangesNothing() =
        test {
            stored()
            known()
            val version = found().version
            val answer = CompletableDeferred<Unit>()
            backend.answerGates["PATCH"] = answer

            val saved = async { logs.save(GAME, loved, draftAt(version)) }
            runCurrent()
            session.value = AuthState.SignedOut
            runCurrent()
            answer.complete(Unit)
            advanceUntilIdle()

            assertEquals(LogSave.Dropped, saved.await())
            assertNull(record())
        }

    /** Holds the answer of the DELETE, takes the removal back and picks Completed before it arrives. */
    private fun TestScope.removeUndoAndPick() {
        val answer = CompletableDeferred<Unit>()
        backend.answerGates["DELETE"] = answer
        // Only what is ready runs until the answer comes: letting time pass would end the request by its timeout.
        repository.removeFromCollection(GAME)
        runCurrent()
        assertNull(backend.statuses[GAME], "the server has removed it")
        repository.undo(repository.notice.value!!.id)
        runCurrent()
        repository.setStatus(GAME, LibraryStatus.Completed)
        runCurrent()
        assertEquals(emptyList(), backend.requestsLike("PATCH"), "the removal is still unanswered")
        answer.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun aStatusPickedOverAPendingUndoStillRestoresEveryField() =
        test {
            stored()
            known()

            removeUndoAndPick()

            assertEquals("completed", backend.statuses[GAME])
            assertEquals<Map<String, JsonPrimitive>?>(storedFields, backend.fields[GAME])
            assertEquals(storedCopy, backend.copies[GAME])
            assertTrue(analytics.reported.isEmpty(), "putting a game back is no new add")
        }

    @Test
    fun aStatusPickedOverAnUndoWhoseRemovalNeverLeftSendsNoFieldsOfAnEarlierOne() =
        test {
            stored()
            known()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            repository.undo(repository.notice.value!!.id)
            advanceUntilIdle()
            save(LibraryEntryChange(notes = JsonPrimitive("Act three")), found().version)

            repository.removeFromCollection(GAME)
            repository.undo(repository.notice.value!!.id)
            repository.setStatus(GAME, LibraryStatus.Completed)
            advanceUntilIdle()

            assertEquals("completed", backend.statuses[GAME])
            assertEquals(JsonPrimitive("Act three"), backend.fields[GAME]?.get("notes"))
            assertEquals(
                setOf("status"),
                backend
                    .requestsLike("PATCH")
                    .last()
                    .body
                    ?.keys,
            )
        }

    @Test
    fun aSaveAskedForByAnAccountThatLeavesBeforeItIsSentSendsNothing() =
        test {
            stored()
            known()
            val version = found().version

            val saved = async(start = CoroutineStart.UNDISPATCHED) { logs.save(GAME, loved, draftAt(version)) }
            session.value = AuthState.SignedIn("bob")
            advanceUntilIdle()

            assertEquals(LogSave.Dropped, saved.await())
            assertEquals(emptyList(), backend.requestsLike("PATCH"))
        }

    @Test
    fun undoingARemovalRestoresEveryFieldOfTheLog() =
        test {
            stored()
            known()

            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            assertNull(backend.statuses[GAME])
            repository.undo(repository.notice.value!!.id)
            advanceUntilIdle()

            assertEquals<Map<String, JsonPrimitive>?>(storedFields, backend.fields[GAME])
            assertEquals(storedCopy, backend.copies[GAME])
        }

    /** Removes the game, and has another device add it again with a note of its own, which this tab then reads. */
    private fun TestScope.removedThenAddedElsewhere(note: String) {
        repository.removeFromCollection(GAME)
        advanceUntilIdle()
        backend.changedElsewhere(GAME, "playing")
        backend.fields[GAME] = mutableMapOf("notes" to JsonPrimitive(note))
    }

    private fun lastSent() = backend.requestsLike("PATCH").last().body

    @Test
    fun aRestoreFoundByTheCheckLeavesNothingForALaterUndo() =
        test {
            stored()
            known()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            backend.loseAnswerOnce += "PATCH"
            repository.undo(repository.notice.value!!.id)
            advanceUntilIdle()
            save(LibraryEntryChange(notes = JsonNull), found().version)
            backend.removedElsewhere(GAME)

            val answer = CompletableDeferred<Unit>()
            backend.answerGates["PATCH"] = answer
            repository.setStatus(GAME, LibraryStatus.Completed)
            runCurrent()
            repository.removeFromCollection(GAME)
            repository.undo(repository.notice.value!!.id)
            repository.setStatus(GAME, LibraryStatus.Dropped)
            backend.answerGates.clear()
            answer.complete(Unit)
            advanceUntilIdle()

            assertEquals("dropped", backend.statuses[GAME])
            assertEquals(setOf("status"), lastSent()?.keys)
        }

    @Test
    fun aLaterRemovalNeverTakesTheFieldsOfAnEarlierOne() =
        test {
            stored()
            known()
            removedThenAddedElsewhere("Act three")
            // The tab learns that the game is back, so the next pick names the version it saw.
            assertEquals("Act three", found().notes)
            backend.removedElsewhere(GAME)

            val answer = CompletableDeferred<Unit>()
            backend.answerGates["PATCH"] = answer
            repository.setStatus(GAME, LibraryStatus.Completed)
            runCurrent()
            repository.removeFromCollection(GAME)
            repository.undo(repository.notice.value!!.id)
            repository.setStatus(GAME, LibraryStatus.Dropped)
            backend.answerGates.clear()
            answer.complete(Unit)
            advanceUntilIdle()

            assertEquals("dropped", backend.statuses[GAME])
            assertEquals(setOf("status"), lastSent()?.keys)
        }

    @Test
    fun aSavedLogLeavesNothingForAnOlderUndo() =
        test {
            stored()
            known()
            removedThenAddedElsewhere("Act three")
            val notice = repository.notice.value!!.id
            save(LibraryEntryChange(notes = JsonNull), found().version)
            backend.removedElsewhere(GAME)
            assertEquals(LogRead.Gone, read())

            repository.undo(notice)
            advanceUntilIdle()

            assertEquals("playing", backend.statuses[GAME])
            assertEquals(setOf("status"), lastSent()?.keys)
        }

    @Test
    fun aRestoreFoundByTheCheckIsNotRepeatedByTheStatusPickedOverIt() =
        test {
            stored()
            known()
            repository.removeFromCollection(GAME)
            advanceUntilIdle()
            val answer = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = answer
            backend.loseAnswerOnce += "PATCH"
            // Another device removes the game again just before the status picked over the Undo arrives.
            var removed = false
            backend.intercept = {
                if (!removed && it.body?.get("status") == JsonPrimitive("dropped")) {
                    removed = true
                    backend.removedElsewhere(GAME)
                }
                null
            }
            repository.undo(repository.notice.value!!.id)
            runCurrent()
            repository.setStatus(GAME, LibraryStatus.Dropped)
            backend.gates.clear()
            answer.complete(Unit)
            advanceUntilIdle()

            assertTrue(removed)
            assertEquals("dropped", backend.statuses[GAME])
            assertEquals(setOf("status"), lastSent()?.keys)
        }
}
