// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** Going public and private: the page says Public from the send, a read settles it, nothing is lost or brought back. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ListSaveVisibilityTest : ListSaveFixture() {
    private val publish = """PATCH {"public":true} if-match "1""""
    private val unpublish = """PATCH {"public":false}"""

    private fun makePublicEvents() = analytics.reported.count { it.first == "make_public" }

    @Test
    fun thePageSaysPublicFromTheSendAndTheAnswerConfirmsIt() =
        test {
            openedList()
            val held = CompletableDeferred<Unit>()
            backend.answerGates["PATCH"] = held
            repository.saveList(listId, shown(), ListDraft(isPublic = true)) { outcomes += it }
            runCurrent()
            assertEquals(true, isShownPublic(), "public while the answer is awaited")

            backend.answerGates.clear()
            held.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf("Saved"), told())
            assertEquals(listOf("GET list", publish), log())
            assertEquals(1, makePublicEvents())
        }

    @Test
    fun aLostPublishKeepsThePagePublicUntilTheReadThatSettlesItAnswers() =
        test {
            openedList()
            // The server never got it, and the read that follows cannot be answered at first.
            backend.intercept = { call ->
                if (call.path == "v1/me/library/overview" ||
                    call.line() == publish
                ) {
                    throw FakeLibraryBackend.LostAnswer()
                }
                null
            }
            save(ListDraft(isPublic = true))

            assertEquals(listOf("Unknown"), told())
            assertEquals(true, isShownPublic(), "no read has said otherwise")
            assertEquals(0, makePublicEvents())

            backend.intercept = { null }
            repository.refreshSummary()
            advanceUntilIdle()
            assertEquals(false, isShownPublic(), "the read found it private")
        }

    @Test
    fun aPublishThatLandedButWasNeverAnsweredIsFoundByTheReadAndNotCounted() =
        test {
            openedList()
            backend.loseAnswerOnce += "PATCH"
            backend.intercept = { call ->
                if (isListWrite(call) && backend.seen.count { it.method == "PATCH" } > 1) {
                    throw FakeLibraryBackend.LostAnswer()
                }
                null
            }
            save(ListDraft(isPublic = true))

            assertEquals(listOf("Unknown"), told())
            assertEquals(true, isShownPublic())
            assertEquals(0, makePublicEvents(), "a read that finds it public counts nothing")
        }

    @Test
    fun aSaveAfterALostPublishReadsFirstAndReportsWhatTheServerHolds() =
        test {
            openedList()
            backend.intercept = losing(publish)
            val held = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = held
            save(ListDraft(isPublic = true))
            outcomes.clear()
            backend.seen.clear()
            backend.intercept = { null }

            save(ListDraft(isPublic = true), saved = shown())

            assertEquals(listOf(changed("Co-op")), told())
            assertEquals(listOf("GET list"), log())
        }

    @Test
    fun switchedBackAfterALostPublishPrivateGoesWithoutAVersionAndOnceMoreWhenTheVersionDidNotMove() =
        test {
            openedList()
            backend.intercept = losing(publish)
            val held = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = held
            save(ListDraft(isPublic = true))
            outcomes.clear()
            backend.seen.clear()
            backend.intercept = { null }

            repository.saveList(listId, shown(), ListDraft(isPublic = false)) { outcomes += it }
            runCurrent()
            assertEquals(listOf("Saved"), told())
            assertEquals(listOf(unpublish), log())
            assertEquals(true, isShownPublic(), "the answer's version is not above the publish's")

            advanceTimeBy(5.seconds + 1.seconds)
            runCurrent()
            assertEquals(listOf(unpublish, unpublish), log())
            assertEquals(false, backend.lists.getValue(listId)["public"] == "true")
            assertEquals(false, isShownPublic())
        }

    @Test
    fun privateAppliedFirstThenANameChangedElsewhereIsReported() =
        test {
            openedList(isPublic = true)
            backend.listChangedElsewhere(listId, name = "Theirs")
            val saved = ListHeader(listId, "Co-op", null, 0, true)
            save(ListDraft(name = "Mine", isPublic = false), saved = saved)

            assertEquals(listOf(changed("Theirs")), told())
            assertEquals(listOf(unpublish, "GET list"), log())
            assertEquals("false", backend.lists.getValue(listId)["public"])
        }

    @Test
    fun aBadNameStillMakesTheListPrivateFirst() =
        test {
            openedList(isPublic = true)
            save(ListDraft(name = "  ", isPublic = false))

            assertEquals(listOf("Rejected name"), told())
            assertEquals(listOf(unpublish), log())
            assertEquals("false", backend.lists.getValue(listId)["public"])
        }

    @Test
    fun goingPublicIsNotDoneWhenTheTextChangedElsewhereBeforeTheWrite() =
        test {
            openedList()
            var fired = false
            backend.intercept = { call ->
                if (isListWrite(call) && !fired) backend.listChangedElsewhere(listId, name = "Theirs")
                fired = fired || isListWrite(call)
                null
            }
            save(ListDraft(isPublic = true))

            assertEquals(listOf(changed("Theirs")), told())
            assertEquals("false", backend.lists.getValue(listId)["public"], "not published")
            assertEquals(0, makePublicEvents())
        }

    @Test
    fun anotherDeviceMakingItPublicWhileANameWasTypedIsReportedAsTheSwitch() =
        test {
            openedList()
            backend.listChangedElsewhere(listId, isPublic = true)
            save(ListDraft(name = "Mine"), saved = ListHeader(listId, "Co-op", null, 0, false))

            assertEquals(listOf(changed("Co-op", isPublic = true)), told())
            assertEquals(listOf("GET list"), log())
        }

    @Test
    fun aFormClosedMidPublishAndOpenedAgainSavesAfterTheFirstAndShowsPublic() =
        test {
            openedList()
            val held = CompletableDeferred<Unit>()
            backend.answerGates["PATCH"] = held
            repository.saveList(listId, shown(), ListDraft(isPublic = true)) { outcomes += it }
            runCurrent()
            assertEquals(true, shown().isPublic, "the reopened form shows the same")
            repository.saveList(listId, shown(), ListDraft(name = "Renamed")) { outcomes += it }
            runCurrent()
            assertEquals(1, log().count { it.startsWith("PATCH") }, "the second waits")

            backend.answerGates.clear()
            held.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf("Saved", "Saved"), told())
            assertEquals(
                listOf("GET list", publish, "GET list", """PATCH {"name":"Renamed"} if-match "2""""),
                log(),
            )
        }

    @Test
    fun theReadThatSettlesAPublishNeverJoinsOneThatStartedEarlier() =
        test {
            openedList()
            val held = CompletableDeferred<Unit>()
            backend.answerGates["GET v1/me/library/overview"] = held
            val early = async { repository.refreshSummary() }
            runCurrent()
            backend.intercept = { call ->
                if (isListWrite(
                        call,
                    )
                ) {
                    FakeLibraryBackend.error(HttpStatusCode.TooManyRequests, "rate_limited")
                } else {
                    null
                }
            }
            repository.saveList(listId, shown(), ListDraft(isPublic = true)) { outcomes += it }
            runCurrent()

            assertEquals(listOf("Refused too many"), told())
            assertEquals(2, log().count { it == "GET overview" }, "a new read, not the one in flight")
            assertEquals(true, isShownPublic())
            held.complete(Unit)
            early.await()
            advanceUntilIdle()
            assertEquals(false, isShownPublic(), "the new read settled it")
        }

    @Test
    fun aListMadePublicIsCountedOnceWhenTheServerConfirmsIt() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null, isPublic = true)
            advanceUntilIdle()

            assertEquals(true, isShownPublic(id))
            assertEquals(1, makePublicEvents())
            assertEquals(1, backend.seen.count { it.method == "POST" })
            assertEquals(0, backend.seen.count { it.method == "PATCH" })
        }

    @Test
    fun aLostCreateIsFollowedByAFreshReadSoAPublicListIsNeverUnseen() =
        test {
            repository.refreshSummary()
            backend.loseAnswerOnce += "POST v1/me/lists"
            backend.intercept = { call ->
                if (call.method == "POST" && backend.seen.count { it.method == "POST" } > 1) {
                    throw FakeLibraryBackend.LostAnswer()
                }
                null
            }
            val id = repository.createList("Co-op", null, isPublic = true)
            advanceUntilIdle()

            assertEquals("true", backend.lists.getValue(id)["public"])
            assertEquals(true, isShownPublic(id), "the page learned of the list the answer never told of")
        }

    @Test
    fun aDeleteThatWaitedForALostCreateIsStillSent() =
        test {
            repository.refreshSummary()
            backend.loseAnswerOnce += "POST v1/me/lists"
            backend.intercept = { call ->
                if (call.method == "POST" && backend.seen.count { it.method == "POST" } > 1) {
                    throw FakeLibraryBackend.LostAnswer()
                }
                null
            }
            val id = repository.createList("Co-op", null)
            runCurrent()
            repository.deleteList(id)
            advanceUntilIdle()

            assertEquals(true, "DELETE" in log())
            assertEquals(null, backend.lists[id])
        }
}
