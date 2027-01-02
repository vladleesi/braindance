// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A pasted list or a file, from its rows to the saved games. */
internal class ImportListTest : ImportFixture() {
    private val titlesAsked get() = server.lookups.flatMap { call -> call.rows.map { it.second } }

    @Test
    fun aServerThatCannotFindGamesOffersNoList() =
        test {
            server.canMatch = false
            open()

            import.listSteps.openSource(ImportStep.Paste)

            assertFalse(state.canMatch)
            assertEquals(ImportStep.Platform, state.step)
        }

    /** The page was opened before the server was rolled back. */
    @Test
    fun aServerThatNoLongerFindsGamesIsAskedForNone() =
        test {
            open()
            import.listSteps.openSource(ImportStep.Paste)
            advanceUntilIdle()
            server.canMatch = false

            paste(listOf(row(1)), isHeld = true)

            assertEquals(ImportStopReason.Off, state.stop)
            assertEquals(ImportGate.Closed, state.gate)
            assertTrue(server.lookups.isEmpty())
        }

    @Test
    fun aListOpenedFromThePickerGoesBackToThePickerWithThePicksKept() =
        test {
            open()
            pick(1..2)

            import.listSteps.openSource(ImportStep.Paste)
            advanceUntilIdle()
            assertEquals(ImportStep.Paste, state.step)
            import.back()
            advanceUntilIdle()

            assertEquals(ImportStep.Pick, state.step)
            assertEquals(2, state.picks.size)
        }

    @Test
    fun aListWhereEveryTitleIsFoundGoesStraightToTheReviewAndSaves() =
        test {
            open()
            server.library(ANN)[3] = "wishlist"
            server.library(ANN)[4] = "playing"

            assertTrue(paste((1..4).map { row(it) }))

            assertEquals(ImportStep.Review, state.step)
            assertEquals(
                listOf(ImportRowKind.Add, ImportRowKind.Add, ImportRowKind.Add, ImportRowKind.Owned),
                state.rows.map { it.kind },
            )
            import.startImport()
            advanceUntilIdle()

            val batch = server.sent.single()
            assertEquals("paste", batch.source)
            assertEquals("fill", batch.mode)
            assertEquals(listOf(1L, 2L, 3L), batch.ids)
            assertEquals(listOf(3L), batch.fromWishlist)
            assertTrue(batch.rows.all { it["keep_status"]?.jsonPrimitive?.content == "true" })
            assertEquals(ImportStep.Done, state.step)
            assertEquals(3, state.imported)
            assertEquals(1, state.already)
            assertEquals(
                listOf("paste" to "1-9"),
                analytics.reported.map {
                    it.second["import_source"] to
                        it.second["games"]
                },
            )
        }

    @Test
    fun whatTheFileSaysGoesWithItsGameAndAChangedStatusIsNotKept() =
        test {
            open()
            val told =
                row(1).copy(statusFromFile = true, verdict = "love", hours = 12.5, notes = "Twice", platformId = 6)

            paste(listOf(told, row(2), row(3)))
            import.change(3, LibraryStatus.Completed)
            import.startImport()
            advanceUntilIdle()

            val (first, second, third) = server.sent.single().rows
            assertEquals("love", first["rating"]?.jsonPrimitive?.content)
            assertEquals("12.5", first["hours"]?.jsonPrimitive?.content)
            assertEquals("Twice", first["notes"]?.jsonPrimitive?.content)
            assertEquals("6", first["platform_id"]?.jsonPrimitive?.content)
            assertNull(first["keep_status"])
            assertEquals("true", second["keep_status"]?.jsonPrimitive?.content)
            assertNull(third["keep_status"])
            assertEquals("completed", third["status"]?.jsonPrimitive?.content)
            assertNull(second["rating"])
        }

    @Test
    fun aRowThatBreaksARuleSendsNothing() =
        test {
            open()
            val requests = server.requests.size

            assertFalse(paste(listOf(row(1), row(1, title = "Game 2"))))
            assertFalse(import.listSteps.useRows("paste", listOf(row(1).copy(hours = -1.0)), isNewInput = false))
            advanceUntilIdle()

            assertEquals(requests, server.requests.size)
            assertEquals(ImportStep.Questions, state.step)
        }

    @Test
    fun titlesGoFiftyAtATimeAndGameNumbersAHundred() =
        test {
            open()

            paste((1..120).map { row(it) } + (1000..1149).map { row(it, title = null, gameId = it) })

            assertEquals(listOf(100, 50, 50, 50, 20), server.lookups.map { it.rows.size })
            assertTrue(server.lookups.take(2).all { call -> call.rows.all { it.first != null } })
            assertEquals(270, state.rows.size)
        }

    @Test
    fun eachTitleIsAskedOnceAlsoAfterGoingBackToTheQuestions() =
        test {
            open()
            paste(listOf(row(1), row(2, title = "game 1"), row(3, title = "Lost")))
            assertEquals(listOf<String?>("Game 1", "Lost"), titlesAsked)

            import.back()
            assertEquals(ImportStep.Questions, state.step)
            import.listSteps.useRows("paste", listOf(row(1), row(3, title = "Lost"), row(4)), isNewInput = false)
            advanceUntilIdle()

            assertEquals(listOf<String?>("Game 1", "Lost", "Game 4"), titlesAsked)
            assertEquals(ImportStep.Match, state.step)
        }

    @Test
    fun theTitlesThatAreNotClearAreChosenOrLeftOut() =
        test {
            open()
            paste(listOf(row(1), row(2, title = "Twin 2"), row(3, title = "Lost"), row(4, title = "Twin 4")))

            assertEquals(ImportStep.Match, state.step)
            assertEquals(listOf("choose", "not_found", "choose"), state.questions.map { it.result })
            import.listSteps.choose(2, 1002)
            import.listSteps.choose(3, 4)
            import.listSteps.choose(4, null)

            assertEquals(listOf(1002, 4, null), state.questions.map { it.choice?.id })
            assertEquals(listOf(false, false, true), state.questions.map { it.leftOut })
            import.next()
            advanceUntilIdle()
            assertEquals(ImportStep.Review, state.step)
            assertEquals(listOf(1, 1002, 4), state.rows.map { it.game.id })
            import.back()
            assertEquals(ImportStep.Match, state.step)
            assertEquals(
                1002,
                state.questions
                    .first()
                    .choice
                    ?.id,
            )
        }

    @Test
    fun aGameFoundByTheSearchCanBeChosenAndAGameOfTheReviewChanged() =
        test {
            open()
            paste(listOf(row(1, title = "Lost"), row(2)))
            import.search.onSearch("from 70 to 79")
            advanceUntilIdle()

            import.listSteps.choose(1, 70)
            import.next()
            advanceUntilIdle()
            assertEquals(listOf(70, 2), state.rows.map { it.game.id })

            import.listSteps.changeGame(2, 71)
            advanceUntilIdle()

            assertEquals(listOf(70, 71), state.rows.map { it.game.id })
            assertFalse(state.checking)
            import.startImport()
            advanceUntilIdle()
            assertEquals(listOf(70L, 71L), server.sent.single().ids)
        }

    @Test
    fun aTitleLeftOutCanBeGivenAGameFromTheReview() =
        test {
            open()
            paste(listOf(row(1, title = "Lost"), row(2)))
            import.next()
            advanceUntilIdle()
            assertEquals(listOf(2), state.rows.map { it.game.id })
            import.search.onSearch("from 70 to 79")
            advanceUntilIdle()

            import.listSteps.choose(1, 70)
            advanceUntilIdle()

            assertEquals(ImportStep.Review, state.step)
            assertEquals(listOf(70, 2), state.rows.map { it.game.id })
            assertFalse(state.checking)
            import.startImport()
            advanceUntilIdle()
            assertEquals(listOf(70L, 2L), server.sent.single().ids)
        }

    @Test
    fun aReviewOfPickedGamesTakesNoGameForATitle() =
        test {
            open()
            paste(listOf(row(1, title = "Lost"), row(2)))
            import.next()
            advanceUntilIdle()
            repeat(4) { import.back() }
            assertEquals(ImportStep.Platform, state.step)
            pick(4..4)
            review()
            import.change(4, LibraryStatus.Completed)
            import.search.onSearch("from 70 to 79")
            advanceUntilIdle()

            import.listSteps.choose(1, 70)
            advanceUntilIdle()

            assertEquals(listOf(4), state.rows.map { it.game.id })
            assertEquals(LibraryStatus.Completed, state.rows.single().status)
        }

    /**
     * A list of 233 lines, three batches to save, up to its review: one game held already, one on the wishlist, two
     * lines for one game, a title with two games, one the catalogue does not know, and one the player leaves out.
     * Returns what the button counts.
     */
    private suspend fun TestScope.reviewOfAMix(): Int {
        open()
        server.library(ANN)[3] = "completed"
        server.library(ANN)[4] = "wishlist"
        val others = listOf(row(231, title = "game 5"), row(232, title = "Twin 7"), row(233, title = "Nothing Here"))
        paste((1..230).map { row(it) } + others)
        import.listSteps.choose(232, 1007)
        import.next()
        advanceUntilIdle()
        import.change(10, null)
        val counted = state.rows.count { it.kind == ImportRowKind.Add }
        // Added elsewhere after the review, put off, and refused.
        server.library(ANN)[12] = "paused"
        server.deferOnce += 11L
        server.batches +=
            Batch.SaveAndAnswer {
                it.replace(
                    """"igdb_game_id":13,"result":"added"""",
                    """"igdb_game_id":13,"result":"rejected","code":"game_not_found"""",
                )
            }
        server.batches += List(3) { Batch.Refuse(HttpStatusCode.ServiceUnavailable, "unavailable") }
        import.startImport()
        advanceUntilIdle()
        assertEquals(ImportStep.Stopped, state.step)
        return counted
    }

    /** Every game the button counted is on the end page under one of its numbers. */
    private fun assertEveryGameIsAccountedFor(counted: Int) {
        val heldBefore = state.rows.count { it.kind == ImportRowKind.Owned }
        val accounted =
            state.imported + (state.already - heldBefore) + state.foundAgain + state.failed.size +
                state.notImported + state.unsureCount
        assertEquals(counted, accounted)
    }

    /** What the download of the rows that did not come in is made from. */
    @Test
    fun theRowsOfAGameAndTheGamesNeverSentAreKnownAfterAStop() =
        test {
            reviewOfAMix()
            // Two lines of one title became one game.
            assertEquals(listOf(5, 231), rowsOfGames()[5]?.sorted())

            import.stopHere()
            advanceUntilIdle()

            val notSent = import.listSteps.notSent()
            assertEquals(state.notImported, notSent.size)
            assertTrue(notSent.all { it in rowsOfGames() })
        }

    private fun rowsOfGames(): Map<Int, List<Int>> =
        import.listSteps
            .gameRows()
            .chunked(2)
            .groupBy({ it[1] }, { it[0] })

    @Test
    fun everyGameTheButtonCountsIsOnTheEndPageAfterSaveTheRest() =
        test {
            val counted = reviewOfAMix()
            assertEquals(229, counted)

            import.saveRest()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(226 to 2, state.imported to state.already)
            assertEquals(listOf(11, 13), state.failed.map { it.game.id }.sorted())
            assertEquals(listOf(10), state.rows.filter { it.kind == ImportRowKind.LeftOut }.map { it.game.id })
            assertEveryGameIsAccountedFor(counted)
            import.retryPostponed()
            advanceUntilIdle()
            assertEquals(227 to 1, state.imported to state.failed.size)
            assertEveryGameIsAccountedFor(counted)
        }

    @Test
    fun everyGameTheButtonCountsIsOnTheEndPageAfterStoppingHalfway() =
        test {
            val counted = reviewOfAMix()

            import.stopHere()
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            // The third batch was never sent, and nobody knows what became of the second.
            assertEquals(29 to 100, state.notImported to state.unsureCount)
            assertEveryGameIsAccountedFor(counted)
        }

    @Test
    fun whatTheDatabaseDidNotAnswerIsAskedAgainOnlyOnRequest() =
        test {
            open()
            paste(listOf(row(1), row(2, title = "Flaky 2")))

            assertEquals(ImportStep.Match, state.step)
            assertEquals(listOf("unavailable"), state.questions.map { it.result })
            server.lookups.clear()
            val gate = CompletableDeferred<Unit>()
            server.lookupQueue += Lookup.Hold(gate)
            import.listSteps.lookUpAgain()
            runCurrent()
            import.listSteps.lookUpAgain()
            runCurrent()

            assertTrue(state.looking)
            assertEquals(ImportStep.Match, state.step)
            assertEquals(1, state.questions.size)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf<String?>("Flaky 2"), titlesAsked)
            assertFalse(state.looking)
            assertTrue(state.questions.isEmpty())
        }

    /** The number of the file finds nothing, and the look-up of its title gets no answer. */
    @Test
    fun aTitleThatWasNeverAnsweredIsNotCalledNotFound() =
        test {
            open()
            server.unknownIds += listOf(9001L, 9002L)

            paste(listOf(row(1, title = "Game 1", gameId = 9001), row(2, title = "Flaky 2", gameId = 9002)))

            assertEquals(ImportStep.Match, state.step)
            assertEquals(listOf("unavailable"), state.questions.map { it.result })
            import.listSteps.lookUpAgain()
            advanceUntilIdle()
            assertTrue(state.questions.isEmpty(), "Asked again, the title has its game.")
        }

    /** A number that found nothing says so once its title was looked up and found nothing either. */
    @Test
    fun aNumberAndATitleThatBothFindNothingAreNotFound() =
        test {
            open()
            server.unknownIds += 9000L

            paste(listOf(row(1, title = "Nobody", gameId = 9000)))

            assertEquals(listOf("not_found"), state.questions.map { it.result })
        }

    @Test
    fun aDatabaseThatDoesNotAnswerStopsTheLookUpAndGoingOnAsksOnlyTheRest() =
        test {
            open()
            server.lookupQueue += listOf(Lookup.Answer, Lookup.NoneAvailable, Lookup.NoneAvailable)

            paste((1..60).map { row(it) })

            assertEquals(ImportStep.LookingUp, state.step)
            assertFalse(state.looking)
            assertEquals(ImportStopReason.Other, state.stop)
            assertEquals(50 to 60, state.asked to state.asks)
            assertEquals(3, server.lookups.size)
            import.listSteps.lookUpAgain()
            advanceUntilIdle()
            assertEquals(
                10,
                server.lookups
                    .last()
                    .rows.size,
            )
            assertEquals(ImportStep.Review, state.step)
        }

    @Test
    fun aLostConnectionIsTriedTwiceMoreWithPausesAndThenStops() =
        test {
            open()
            server.lookupQueue += List(3) { Lookup.Drop }
            import.listSteps.openSource(ImportStep.Paste)
            import.listSteps.askAboutText()

            import.listSteps.useRows("paste", listOf(row(1)), isNewInput = false)
            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(1, server.lookups.size)
            advanceTimeBy(2.seconds)
            assertEquals(2, server.lookups.size)
            advanceUntilIdle()

            assertEquals(3, server.lookups.size)
            assertEquals(ImportStopReason.Connection, state.stop)
            assertEquals(ImportStep.LookingUp, state.step)
        }

    @Test
    fun aBusyServerIsWaitedForFiveMinutesAtMost() =
        test {
            open()
            val busy = Lookup.Refuse(HttpStatusCode.ServiceUnavailable, "import_busy", retryAfter = "3")
            server.lookupQueue += List(200) { busy }
            import.listSteps.openSource(ImportStep.Paste)
            import.listSteps.askAboutText()

            import.listSteps.useRows("paste", listOf(row(1)), isNewInput = false)
            runCurrent()
            assertTrue(state.waiting)
            advanceTimeBy(4.minutes)
            assertTrue(state.looking)
            advanceUntilIdle()

            assertFalse(state.looking)
            assertFalse(state.waiting)
            assertEquals(ImportStopReason.Other, state.stop)
            assertEquals(101, server.lookups.size)
        }

    @Test
    fun theDaysLimitStopsAndThePlayerGoesOnWithWhatWasFound() =
        test {
            open()
            server.lookupQueue +=
                listOf(Lookup.Answer, Lookup.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", "7200"))

            paste((1..60).map { row(it) })

            assertEquals(ImportStopReason.DailyLimit, state.stop)
            assertEquals(clock.now() + 120.minutes, state.retryAt)
            assertEquals(2, server.lookups.size)
            import.next()
            advanceUntilIdle()
            assertEquals(ImportStep.Match, state.step)
            assertEquals(10, state.questions.size)
            import.listSteps.leaveRest()
            import.next()
            advanceUntilIdle()
            assertEquals(50, state.rows.size)
        }

    @Test
    fun aShortLimitIsWaitedForOnlyAFewTimes() =
        test {
            open()
            val limited = Lookup.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", "1")
            server.lookupQueue += List(20) { limited }

            paste(listOf(row(1)))

            assertEquals(6, server.lookups.size)
            assertEquals(ImportStopReason.Other, state.stop)
        }

    @Test
    fun importsSwitchedOffCloseThePageAndTheDraftStays() =
        test {
            open()
            server.lookupQueue += Lookup.Refuse(HttpStatusCode.ServiceUnavailable, "imports_off")

            paste(listOf(row(1)))

            assertEquals(ImportGate.Closed, state.gate)
            assertEquals(ImportStopReason.Off, state.stop)
            assertEquals(1, server.lookups.size)
            assertTrue(import.warnsBeforeClosing())
        }

    @Test
    fun anAnswerToAStoppedLookUpIsNotUsed() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.lookupQueue += Lookup.Hold(gate)
            paste(listOf(row(1)), isHeld = true)

            import.listSteps.stopLookUp()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(ImportStep.LookingUp, state.step)
            assertEquals(ImportStopReason.Player, state.stop)
            assertEquals(0 to 1, state.asked to state.asks)
            import.listSteps.lookUpAgain()
            advanceUntilIdle()
            assertEquals(ImportStep.Review, state.step)
            assertEquals(2, server.lookups.size)
        }

    @Test
    fun goingBackDuringALookUpEndsIt() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.lookupQueue += Lookup.Hold(gate)
            paste((1..60).map { row(it) }, isHeld = true)

            import.back()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(ImportStep.Questions, state.step)
            assertFalse(state.looking)
            assertEquals(1, server.lookups.size)
        }

    @Test
    fun aSessionThatEndsHidesTheListUntilTheSameAccountSignsInAgain() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.lookupQueue += Lookup.Hold(gate)
            paste((1..60).map { row(it) }, isHeld = true)
            val draft = state.draft

            sessionEndsByItself()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(ImportGate.SignedOut, state.gate)
            assertTrue(state.questions.isEmpty() && state.rows.isEmpty())
            assertEquals(0, state.asks)
            assertEquals(1, server.lookups.size)

            signIn(ANN)
            assertNull(state.gate)
            assertEquals(draft, state.draft)
            assertEquals(ImportStep.LookingUp, state.step)
            assertEquals(ImportStopReason.SignedOut, state.stop)
            import.listSteps.lookUpAgain()
            advanceUntilIdle()
            assertEquals(ImportStep.Review, state.step)
        }

    @Test
    fun anotherAccountGetsNothingOfTheList() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.lookupQueue += Lookup.Hold(gate)
            paste((1..60).map { row(it) }, isHeld = true)
            val draft = state.draft

            sessionEndsByItself()
            signIn(BOB)
            gate.complete(Unit)
            advanceUntilIdle()

            assertNotEquals(draft, state.draft)
            assertEquals(ImportStep.Platform, state.step)
            assertFalse(import.warnsBeforeClosing())
            assertTrue(server.lookups.none { it.token == "token-$BOB" })
        }

    @Test
    fun typedTextAloneWarnsBeforeClosingAndStaysThroughAnEndedSession() =
        test {
            open()
            import.listSteps.openSource(ImportStep.Paste)
            assertFalse(import.warnsBeforeClosing())

            import.listSteps.keepText(true)
            assertTrue(import.warnsBeforeClosing())
            sessionEndsByItself()

            assertEquals(ImportGate.SignedOut, state.gate)
            assertTrue(import.keepsHiddenPicks())
        }

    @Test
    fun replacingSendsAlsoTheGamesInTheLibraryThatBringSomething() =
        test {
            open()
            server.library(ANN)[1] = "playing"
            server.library(ANN)[2] = "playing"
            paste(listOf(row(1).copy(hours = 3.0), row(2), row(3)))

            import.listSteps.replaceExisting(true)
            import.startImport()
            advanceUntilIdle()

            val batch = server.sent.single()
            assertEquals("replace", batch.mode)
            assertEquals(listOf(1L, 3L), batch.ids)
            assertEquals("backlog", batch.statuses.first())
            assertEquals(
                "true",
                batch.rows
                    .first()["keep_status"]
                    ?.jsonPrimitive
                    ?.content,
            )
            assertEquals(1, state.updated)
            assertEquals(1, state.already)
        }

    @Test
    fun withoutReplacingAGameInTheLibraryIsNotSent() =
        test {
            open()
            server.library(ANN)[1] = "playing"
            paste(listOf(row(1).copy(hours = 3.0), row(2)))

            import.startImport()
            advanceUntilIdle()

            assertEquals("fill", server.sent.single().mode)
            assertEquals(listOf(2L), server.sent.single().ids)
        }

    @Test
    fun longNotesAreSentInRequestsTheServerTakes() =
        test {
            open()
            val notes = listOf("\uD83C\uDFAE".repeat(1_000), "游".repeat(2_000), "\n".repeat(2_000))
            paste((1..150).map { row(it).copy(notes = notes[it % notes.size]) })

            import.startImport()
            advanceUntilIdle()

            assertTrue(server.sent.size > 1)
            assertTrue(server.sent.all { it.bytes < 256 * 1024 }, "${server.sent.map { it.bytes }}")
            assertTrue(server.sent.all { it.ids.size <= 100 })
            assertEquals((1L..150L).toList(), server.sent.flatMap { it.ids })
            assertEquals(150, state.imported)
        }

    @Test
    fun aListLeftOutAsAWholeAsksNothingAndImportsNothing() =
        test {
            open()

            paste(emptyList())

            assertEquals(ImportStep.Review, state.step)
            assertTrue(server.lookups.isEmpty())
            import.startImport()
            assertTrue(server.sent.isEmpty())
        }

    @Test
    fun coversChosenAfterAListAreSavedAsPicked() =
        test {
            open()
            paste(listOf(row(1)))
            import.back()
            import.back()
            import.back()
            assertEquals(ImportStep.Platform, state.step)

            pickAndImport(2..2)
            advanceUntilIdle()

            assertEquals("picks", server.sent.single().source)
            assertEquals(listOf(2L), server.sent.single().ids)
        }
}
