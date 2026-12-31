// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** How a run sends its batches, what it does with each answer, and what a stopped run leaves. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportRunTest : ImportFixture() {
    private val busy = Batch.Refuse(HttpStatusCode.ServiceUnavailable, "library_busy")
    private val limited = Batch.Refuse(HttpStatusCode.TooManyRequests, "rate_limited")

    private fun dailyLimit() = Batch.Refuse(HttpStatusCode.TooManyRequests, "import_daily_limit", "80000")

    private fun TestScope.sentAt(): List<Long> {
        val times = mutableListOf<Long>()
        var seen = 0
        while (server.sent.size < 20) {
            if (server.sent.size > seen) {
                times += testScheduler.currentTime / 1000
                seen = server.sent.size
            }
            if (state.step != ImportStep.Saving) return times
            advanceTimeBy(1.seconds)
            runCurrent()
        }
        return times
    }

    @Test
    fun batchesOfAHundredGoInOrderUnderOneId() =
        test {
            open()
            pickAndImport(1..250)
            advanceUntilIdle()

            assertEquals(listOf(100, 100, 50), server.sent.map { it.ids.size })
            assertEquals((1L..250L).toList(), server.sent.flatMap { it.ids })
            assertEquals(
                1,
                server.sent
                    .map { it.importId to it.startedAt }
                    .distinct()
                    .size,
            )
            assertEquals(ImportStep.Done, state.step)
            assertEquals(250, state.imported)
        }

    @Test
    fun aBusyLibraryIsAskedAgainAfterTwoAndFiveSeconds() =
        test {
            open()
            server.batches += List(3) { busy }
            pickAndImport(1..3)
            val start = testScheduler.currentTime / 1000
            runCurrent()

            assertEquals(listOf(0L, 2L, 7L), sentAt().map { it - start })
            assertEquals(ImportStep.Stopped, state.step)
            assertEquals(ImportStopReason.Other, state.stop)
            assertEquals(emptyList(), state.unsure, "a busy library writes nothing")
        }

    @Test
    fun tooManyRequestsWaitAsLongAsTheServerSaysFiveTimesAtMost() =
        test {
            open()
            server.batches +=
                listOf(
                    Batch.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", "4"),
                    Batch.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", "90"),
                ) + List(4) { limited }
            pickAndImport(1..3)
            val start = testScheduler.currentTime / 1000
            runCurrent()

            assertEquals(listOf(0L, 4L, 64L, 74L, 84L, 94L), sentAt().map { it - start })
            assertEquals(ImportStep.Stopped, state.step)
            assertEquals(0, state.saved)
        }

    @Test
    fun aSavedBatchWhoseAnswerIsLostNeverReadsAsUnchanged() =
        test {
            val later =
                listOf(
                    busy,
                    Batch.Refuse(HttpStatusCode.ServiceUnavailable, "imports_off"),
                    limited,
                    Batch.Refuse(HttpStatusCode.Conflict, "import_closed"),
                    Batch.Refuse(HttpStatusCode.ServiceUnavailable, "unavailable"),
                    Batch.Refuse(HttpStatusCode.InternalServerError, "internal_error"),
                    Batch.SaveAndGarble,
                    Batch.Refuse(HttpStatusCode.BadRequest, "invalid_request"),
                )
            // How often each case is asked: the lost answer, then as often as that refusal is worth.
            val attempts = listOf(3, 2, 7, 2, 3, 3, 3, 2)
            open()
            for ((index, refusal) in later.withIndex()) {
                val name = "attempt answered ${(refusal as? Batch.Refuse)?.code ?: "unreadably"}"
                val first = index * 1000 + 1
                server.batches.clear()
                server.batches += Batch.SaveAndDrop
                server.batches += List(6) { refusal }
                server.sent.clear()
                server.requests.clear()
                pickAndImport(first..first + 149)
                advanceUntilIdle()

                assertEquals(ImportStep.Stopped, state.step, name)
                assertEquals((first..first + 99).toList(), state.unsure.map { it.id }, name)
                assertEquals(attempts[index], server.sent.size, "no request beyond the saver's own, $name")
                val id = server.sent.first().importId
                assertTrue(server.sent.all { it.importId == id }, name)

                server.batches.clear()
                server.sent.clear()
                import.saveRest()
                advanceUntilIdle()

                assertEquals(ImportStep.Done, state.step, name)
                assertEquals(150, state.imported + state.foundAgain, name)
                assertEquals(150, server.library(ANN).keys.count { it in first..first + 149 }, name)
                assertEquals(emptyList(), state.unsure, name)
                if ((refusal as? Batch.Refuse)?.code == "import_closed") {
                    assertNotEquals(id, server.sent.first().importId, name)
                } else {
                    assertEquals(id, server.sent.first().importId, name)
                }
                import.leave()
                advanceUntilIdle()
            }
        }

    @Test
    fun openPagesAreToldOfEveryBatchThatWentInOrMayHave() =
        test {
            open()
            val before = library.memory.value.importRevision
            server.batches += listOf(Batch.Save, Batch.SaveAndDrop, Batch.SaveAndDrop, Batch.SaveAndDrop)

            pickAndImport(1..150)
            advanceUntilIdle()

            assertEquals(ImportStep.Stopped, state.step)
            assertEquals(before + 2, library.memory.value.importRevision)
        }

    @Test
    fun aRefusalHalfwayKeepsTheRest() =
        test {
            val refusals =
                listOf(
                    dailyLimit() to ImportStopReason.DailyLimit,
                    Batch.Refuse(HttpStatusCode.ServiceUnavailable, "imports_off") to ImportStopReason.Off,
                    Batch.Refuse(HttpStatusCode.Conflict, "import_closed") to ImportStopReason.NewImport,
                    Batch.Refuse(HttpStatusCode.Conflict, "import_mismatch") to ImportStopReason.NewImport,
                    Batch.Refuse(HttpStatusCode.Conflict, "import_full") to ImportStopReason.NewImport,
                    Batch.Refuse(HttpStatusCode.BadRequest, "invalid_request") to ImportStopReason.Other,
                    Batch.Refuse(HttpStatusCode.NotFound, "not_found") to ImportStopReason.Other,
                    Batch.Refuse(HttpStatusCode.PayloadTooLarge, "payload_too_large") to ImportStopReason.Other,
                    Batch.Refuse(HttpStatusCode.UnsupportedMediaType, "unsupported") to ImportStopReason.Other,
                )
            open()
            for ((index, case) in refusals.withIndex()) {
                val (refusal, reason) = case
                val name = refusal.code
                val first = index * 1000 + 1
                server.batches.clear()
                server.batches += listOf(Batch.Save, refusal)
                server.sent.clear()
                pickAndImport(first..first + 299)
                advanceUntilIdle()

                assertEquals(ImportStep.Stopped, state.step, name)
                assertEquals(reason, state.stop, name)
                assertEquals(100 to 300, state.imported to state.total, name)
                assertEquals(emptyList(), state.unsure, name)
                assertEquals(2, server.sent.size, "no further request, $name")
                if (reason == ImportStopReason.DailyLimit) {
                    assertEquals(clock.now + 80_000.seconds, state.retryAt)
                    advanceTimeBy(30.hours)
                    assertEquals(2, server.sent.size, "no timer")
                }
                if (reason == ImportStopReason.Off) assertEquals(ImportGate.Closed, state.gate, name)

                server.batches.clear()
                server.sent.clear()
                import.saveRest()
                advanceUntilIdle()

                assertEquals(ImportStep.Done, state.step, name)
                assertEquals(300, state.imported, name)
                assertNull(state.gate, name)
                import.leave()
                advanceUntilIdle()
            }
        }

    @Test
    fun anImportOlderThanADayGoesOnUnderANewId() =
        test {
            open()
            server.batches += listOf(Batch.Save, Batch.Refuse(HttpStatusCode.BadRequest, "invalid_request"))
            pickAndImport(1..150)
            advanceUntilIdle()
            server.now = "2026-12-30T10:00:00Z"

            import.saveRest()
            advanceUntilIdle()

            assertNotEquals(server.sent.first().importId, server.sent.last().importId)
            assertEquals("2026-12-30T10:00:00Z", server.sent.last().startedAt)
            assertEquals(
                listOf("100-999", "10-99"),
                analytics.reported.map { it.second["games"] },
                "the old one is counted first",
            )
        }

    @Test
    fun stopSendsNoFurtherBatchAndWaitsForTheOneOnItsWay() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.batches += listOf(Batch.Save, Batch.Hold(gate))
            pickAndImport(1..300)
            runCurrent()
            assertEquals(ImportStep.Saving, state.step)
            assertEquals(100, state.saved)

            import.stop()
            runCurrent()
            assertEquals(ImportStep.Saving, state.step)
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(200, state.imported)
            assertEquals(2, server.sent.size)
        }

    @Test
    fun stopEndsAPauseAtOnce() =
        test {
            open()
            server.batches += Batch.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", "60")
            pickAndImport(1..3)
            runCurrent()
            val start = testScheduler.currentTime

            import.stop()
            advanceUntilIdle()

            assertEquals(start, testScheduler.currentTime)
            assertEquals(ImportStep.Done, state.step)
            assertEquals(1, server.sent.size)
        }

    @Test
    fun stoppingHereNamesTheGamesThatMayBeIn() =
        test {
            open()
            server.batches += listOf(Batch.Save) + List(3) { Batch.SaveAndDrop }
            pickAndImport(1..150)
            advanceUntilIdle()

            import.stopHere()

            assertEquals(ImportStep.Done, state.step)
            assertEquals((101..150).toList(), state.unsure.map { it.id })
            assertEquals(100, state.imported)
            assertEquals(0, state.notImported)
        }

    @Test
    fun aRetryAfterStopSendsOnlyTheGamesPutOff() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.deferOnce += 10L
            server.batches += listOf(Batch.Save, Batch.Hold(gate))
            pickAndImport(1..250)
            runCurrent()
            import.stop()
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(10), state.failed.map { it.game.id })
            assertEquals(50, state.notImported)
            server.sent.clear()

            import.retryPostponed()
            advanceUntilIdle()

            assertEquals(listOf(listOf(10L)), server.sent.map { it.ids })
            assertEquals(ImportStep.Done, state.step)
        }

    @Test
    fun aRetryAfterStopHereSendsOnlyTheGamesPutOff() =
        test {
            open()
            server.deferOnce += 10L
            server.batches += listOf(Batch.Save) + List(3) { Batch.SaveAndDrop }
            pickAndImport(1..250)
            advanceUntilIdle()
            import.stopHere()
            server.sent.clear()

            import.retryPostponed()
            advanceUntilIdle()

            assertEquals(listOf(listOf(10L)), server.sent.map { it.ids })
            assertEquals(ImportStep.Done, state.step)
        }

    @Test
    fun aGameRemovedSinceTheSaveStillCountsAsImported() =
        test {
            open()
            server.batches += List(3) { Batch.SaveAndDrop }
            pickAndImport(1..3)
            advanceUntilIdle()
            server.library(ANN).remove(1L)

            import.saveRest()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(3, state.imported)
            assertEquals(0, state.already)
        }

    @Test
    fun aLostBatchThatWasSavedAndGoesAgainUnderANewIdIsNotCalledOwnedBefore() =
        test {
            open()
            server.batches += List(3) { Batch.SaveAndDrop }
            pickAndImport(1..3)
            advanceUntilIdle()
            server.now = "2026-12-30T11:00:00Z"

            import.saveRest()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(3, state.foundAgain)
            assertEquals(0 to 0, state.imported to state.already)
            assertEquals(listOf("1-9"), analytics.reported.map { it.second["games"] })
            import.leave()
            assertEquals(1, analytics.reported.size, "counted once")
        }

    @Test
    fun aRepeatKeepsThePlaceThatWasSentWhenTheGameWasChangedSince() =
        test {
            open()
            server.batches += List(3) { Batch.SaveAndDrop }
            pickAndImport(1..2)
            advanceUntilIdle()
            server.library(ANN)[1L] = "completed"

            import.saveRest()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(listOf(ImportPlace("backlog", 2)), state.places)
        }

    @Test
    fun theRestGoesTheDayAfterTheDailyLimitWithNothingTwice() =
        test {
            open()
            server.batches += listOf(Batch.Save, dailyLimit())
            pickAndImport(1..150)
            advanceUntilIdle()
            assertEquals(ImportStopReason.DailyLimit, state.stop)
            server.now = "2026-12-30T11:00:00Z"
            server.sent.clear()

            import.saveRest()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals((101L..150L).toList(), server.sent.single().ids)
            assertEquals("2026-12-30T11:00:00Z", server.sent.single().startedAt)
            assertEquals(150, state.imported)
            assertEquals(150, server.library(ANN).size)
            assertEquals(listOf("100-999", "10-99"), analytics.reported.map { it.second["games"] })
        }

    @Test
    fun aSecondPressOfImportSendsNothingWhileOneRuns() =
        test {
            open()
            server.batches += Batch.Hold(CompletableDeferred())
            pickAndImport(1..3)
            runCurrent()

            import.startImport()
            import.saveRest()
            import.leftDone()
            advanceTimeBy(1.seconds)

            assertEquals(1, server.sent.size)
        }

    @Test
    fun anAnswerThatDoesNotFitItsBatchSettlesNothing() =
        test {
            val wrong =
                mapOf<String, (String) -> String>(
                    "a game is missing" to { it.replace(Regex(""",\{"igdb_game_id":\d+,[^}]*}]}$"""), "]}") },
                    "a game comes twice" to { it.replace(Regex("""("results":\[)(\{[^}]*})"""), "$1$2,$2") },
                    "another game is answered" to
                        { it.replaceFirst(Regex(""""igdb_game_id":\d+"""), """"igdb_game_id":9""") },
                    "another import is answered" to { it.replace(Regex(""""id":"[^"]+""""), """"id":"other"""") },
                    "an outcome nobody knows" to { it.replaceFirst(""""result":"added"""", """"result":"parked"""") },
                    "a status is not told" to { it.replaceFirst(Regex(""","status":"[a-z]+""""), "") },
                )
            open()
            for ((index, case) in wrong.entries.withIndex()) {
                val (name, change) = case
                val ids = index * 1000 + 1001..index * 1000 + 1003
                server.batches += List(3) { Batch.SaveAndAnswer(change) }
                pickAndImport(ids)
                advanceUntilIdle()

                assertEquals(ImportStep.Stopped, state.step, name)
                assertEquals(ids.toList(), state.unsure.map { it.id }, name)
                assertEquals(0, state.saved, name)

                import.saveRest()
                advanceUntilIdle()

                assertEquals(ImportStep.Done, state.step, name)
                assertEquals(3, state.imported, name)
                import.leave()
                advanceUntilIdle()
            }
        }

    @Test
    fun aRetryThatBreaksOffStillSendsNoGameTheStopGaveUp() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.deferOnce += 10L
            server.batches += listOf(Batch.Save, Batch.Hold(gate))
            pickAndImport(1..250)
            runCurrent()
            import.stop()
            gate.complete(Unit)
            advanceUntilIdle()
            server.batches += List(3) { Batch.SaveAndDrop }
            server.sent.clear()
            import.retryPostponed()
            advanceUntilIdle()

            import.saveRest()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(List(4) { listOf(10L) }, server.sent.map { it.ids })
        }

    @Test
    fun aRunStoppedByThePlayerStaysStoppedWhenTheTokenIsRefused() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.batches += Batch.Hold(gate, Batch.Refuse(HttpStatusCode.Unauthorized, "unauthorized"))
            pickAndImport(1..150)
            runCurrent()

            import.stop()
            gate.complete(Unit)
            advanceUntilIdle()
            signIn(ANN)

            assertEquals(ImportStep.Done, state.step)
            assertEquals(150, state.notImported)
        }

    @Test
    fun aStopBeforeTheFirstBatchIsAStopWhateverTheServerAnswers() =
        test {
            open()
            pick(1..3)
            review()
            server.importsAnswer = HttpStatusCode.TooManyRequests

            import.startImport()
            import.stop()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(3, state.notImported)
            assertEquals(emptyList(), server.sent)
        }

    @Test
    fun aStopStaysAStopWhenTheServerThenSaysThatImportsAreOff() =
        test {
            open()
            pick(1..3)
            review()
            server.open = false

            import.startImport()
            import.stop()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(3, state.notImported)
            assertNull(state.gate)
        }

    @Test
    fun aRunThatLostItsSessionSaysSoRatherThanThatSomethingWentWrong() =
        test {
            open()
            server.batches += Batch.Refuse(HttpStatusCode.Unauthorized, "unauthorized")
            pickAndImport(1..3)
            advanceUntilIdle()
            signIn(ANN)

            assertEquals(ImportStep.Stopped to ImportStopReason.SignedOut, state.step to state.stop)
        }
}
