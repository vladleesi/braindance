// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.ui.search.SearchState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Whose games the import holds and as whom it sends them, when a session ends and another begins. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportAccountTest : ImportFixture() {
    private fun assertNothingShows() {
        assertEquals(emptyList(), state.picks)
        assertEquals(emptyList(), state.rows)
        assertEquals(emptyMap(), state.standings)
        assertEquals(emptyList(), state.failed)
        assertEquals(emptyList(), state.unsure)
    }

    private fun tokens() = server.sent.map { it.token }.toSet()

    /** Ann's second batch of three waits for ten seconds after a refusal. */
    private suspend fun TestScope.annWaitsOnHerSecondBatch() {
        open()
        server.batches += listOf(Batch.Save, Batch.Refuse(HttpStatusCode.TooManyRequests, "rate_limited", "10"))
        pickAndImport(1..300)
        advanceTimeBy(1.seconds)
        assertEquals(100, state.saved)
    }

    @Test
    fun nothingOfAnnsGoesOutAsBobOrShowsToHim() =
        test {
            annWaitsOnHerSecondBatch()

            sessionEndsByItself()
            assertEquals(ImportGate.SignedOut, state.gate)
            assertEquals(100 to 300, state.imported to state.total)
            assertNothingShows()
            signIn(BOB)
            advanceTimeBy(5.minutes)
            runCurrent()

            assertEquals(setOf("token-ann"), tokens())
            assertEquals(2, server.sent.size)
            assertEquals(null, state.gate)
            assertEquals(ImportStep.Platform, state.step)
            assertEquals(0, state.total)
            assertNothingShows()
            assertEquals(emptyList(), analytics.reported)
            assertEquals(emptyMap(), server.library(BOB))
        }

    @Test
    fun anAnswerThatArrivesForAnnAfterBobSignedInIsDropped() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.batches += Batch.Hold(gate)
            pickAndImport(1..300)
            runCurrent()

            sessionEndsByItself()
            sessions.signedIn(tokens(BOB))
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, server.sent.size)
            assertEquals(0 to 0, state.imported to state.total)
            assertEquals(emptyList(), analytics.reported)
            assertEquals(null, library.memory.value.games[1])
        }

    @Test
    fun annFindsTheRestAndNothingIsSentUntilSheAsks() =
        test {
            annWaitsOnHerSecondBatch()

            sessionEndsByItself()
            signIn(ANN)
            advanceTimeBy(5.minutes)
            runCurrent()

            assertEquals(2, server.sent.size)
            assertEquals(ImportStep.Stopped, state.step)
            assertEquals(100 to 300, state.imported to state.total)
            val id = server.sent.first().importId

            import.saveRest()
            advanceUntilIdle()

            assertTrue(server.sent.all { it.importId == id })
            assertEquals(ImportStep.Done, state.step)
            assertEquals(300, state.imported)
        }

    @Test
    fun aRefusedTokenEndsTheSessionAndKeepsTheRestForTheSameAccount() =
        test {
            open()
            server.batches += listOf(Batch.Save, Batch.Refuse(HttpStatusCode.Unauthorized, "unauthorized"))
            pickAndImport(1..300)
            advanceUntilIdle()

            assertEquals(ImportGate.SignedOut, state.gate)
            assertEquals(100 to 300, state.imported to state.total)
            signIn(ANN)
            assertEquals(ImportStep.Stopped, state.step)
            assertEquals(emptyList(), state.unsure)
        }

    @Test
    fun aRefusedTokenDoesNotSettleWhatWasLostBefore() =
        test {
            open()
            server.batches += List(3) { Batch.SaveAndDrop }
            pickAndImport(1..150)
            advanceUntilIdle()
            server.batches += Batch.Refuse(HttpStatusCode.Unauthorized, "unauthorized")

            import.saveRest()
            advanceUntilIdle()

            assertEquals(ImportGate.SignedOut, state.gate)
            assertEquals(100, state.unsureCount)
            signIn(ANN)
            assertEquals(ImportStep.Stopped, state.step)
            assertEquals((1..100).toList(), state.unsure.map { it.id })
        }

    @Test
    fun theNextAccountIsNotCountedByTheLibraryOfTheOneBefore() =
        test {
            (10_001L..15_000L).forEach { server.library(ANN)[it] = "backlog" }
            open()
            pick(1..3)
            review()
            assertEquals(5000 to 3, state.held to state.overBy)

            sessionEndsByItself()
            server.overviewGate = CompletableDeferred()
            signIn(BOB)
            pick(1..3)
            import.next()
            import.answer(LibraryStatus.Backlog)
            import.next()
            runCurrent()

            assertTrue(state.checking)
            assertEquals(0 to 0, state.held to state.overBy)
            assertEquals(ImportAudience.Unknown, state.wishlistAudience)
        }

    @Test
    fun standingsThatArriveForAnnAfterBobSignedInAreDropped() =
        test {
            server.library(ANN)[1L] = "backlog"
            open()
            val gate = CompletableDeferred<Unit>()
            server.standingsGate = gate
            import.choosePlatform(ImportPlatform.PlayStation)
            runCurrent()

            sessionEndsByItself()
            sessions.signedIn(tokens(BOB))
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            assertEquals(emptyMap(), state.standings)
        }

    @Test
    fun theProfileThatArrivesForAnnAfterBobSignedInIsDropped() =
        test {
            open()
            pick(1..3)
            val gate = CompletableDeferred<Unit>()
            server.profileGate = gate
            import.next()
            import.answer(LibraryStatus.Backlog)
            import.next()
            runCurrent()

            sessionEndsByItself()
            sessions.signedIn(tokens(BOB))
            runCurrent()
            gate.complete(Unit)
            runCurrent()
            // The next thing Bob does draws what the import holds for him.
            import.choosePlatform(ImportPlatform.Steam)

            assertEquals(ImportAudience.Unknown, state.collectionAudience)
        }

    @Test
    fun picksComeBackToTheAccountThatMadeThem() =
        test {
            open()
            pick(1..3)

            sessionEndsByItself()
            assertEquals(ImportGate.SignedOut, state.gate)
            assertEquals(0, state.total)
            assertNothingShows()
            signIn(ANN)

            assertEquals(null, state.gate)
            assertEquals(listOf(1, 2, 3), state.picks.map { it.id })
            assertEquals(ImportStep.Pick, state.step)
        }

    @Test
    fun anotherAccountNeverSeesThePicksAndTheFirstLosesThem() =
        test {
            open()
            pick(1..3)

            sessionEndsByItself()
            signIn(BOB)
            assertEquals(ImportStep.Platform, state.step)
            assertNothingShows()

            sessionEndsByItself(BOB)
            assertEquals(ImportGate.Guest, state.gate)
            signIn(ANN)
            assertNothingShows()
        }

    @Test
    fun leavingTheAccountOnPurposeDeletesThePicks() =
        test {
            open()
            pick(1..3)

            sessionEndsByItself()
            import.accountLeft(ANN)
            assertEquals(ImportGate.Guest, state.gate)
            signIn(ANN)

            assertNothingShows()
            assertEquals(ImportStep.Platform, state.step)
        }

    @Test
    fun nothingReadForAnAccountStaysWhileItsSessionIsGone() =
        test {
            (10_001L..15_000L).forEach { server.library(ANN)[it] = "backlog" }
            open()
            pick(1..3)
            review()
            assertEquals(5000, state.held)

            sessionEndsByItself()

            assertEquals(0 to 0, state.held to state.overBy)
            assertEquals(null to null, state.platform to state.status)
            assertEquals(ImportAudience.Unknown, state.collectionAudience)
        }

    /**
     * Ann asks to be signed out everywhere, leaves this device before the answer, and Bob signs in and picks. Time
     * stands still while her request waits, so that it does not run into its limit.
     */
    private suspend fun TestScope.annsLateSignOutEverywhere(
        bob: TestScope.() -> Unit,
        check: TestScope.() -> Unit,
    ) {
        val answer = CompletableDeferred<Unit>()
        server.signOutEverywhereGate = answer
        open()
        pick(1..3)
        val everywhere = launch { auth.signOutEverywhere() }
        runCurrent()
        auth.signOut()
        runCurrent()
        sessions.signedIn(tokens(BOB))
        runCurrent()
        import.choosePlatform(ImportPlatform.PlayStation)
        runCurrent()
        import.search.onSearch("from 4 to 5")
        runCurrent()
        listOf(4, 5).forEach(import::toggle)
        bob()
        runCurrent()

        answer.complete(Unit)
        runCurrent()

        assertTrue(everywhere.isCompleted)
        check()
    }

    private fun searches() = server.requests.count { it.startsWith("GET v1/games/search") }

    @Test
    fun theSearchIsGoneWhenTheHiddenDraftFirstShows() =
        test {
            open()
            pick(1..3)
            var atFirstSight: SearchState? = null
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                import.state.first { it.gate == ImportGate.SignedOut }
                atFirstSight = import.search.state.value
            }

            sessionEndsByItself()

            assertEquals(SearchState.Idle, atFirstSight)
        }

    @Test
    fun theSameWordsOfAnotherPlayerAskTheServerAgain() =
        test {
            open()
            pick(1..3)
            val asked = searches()
            signIn(BOB)

            pick(1..3)

            assertEquals(2 * asked, searches())
        }

    @Test
    fun aLateSignOutEverywhereOfAnnKeepsBobsPicks() =
        test {
            annsLateSignOutEverywhere(bob = {}) {
                assertEquals(listOf(4, 5), state.picks.map { it.id })
            }
        }

    @Test
    fun aLateSignOutEverywhereOfAnnLetsBobsImportGoOn() =
        test {
            val batch = CompletableDeferred<Unit>()
            annsLateSignOutEverywhere(
                bob = {
                    server.batches += Batch.Hold(batch)
                    import.next()
                    import.answer(LibraryStatus.Backlog)
                    import.next()
                    runCurrent()
                    import.startImport()
                },
            ) {
                assertEquals(ImportStep.Saving, state.step)
                batch.complete(Unit)
                advanceUntilIdle()
                assertEquals(ImportStep.Done to 2, state.step to state.imported)
            }
        }

    /** From the first step to a batch on its way, in too little time for a held request to run into its limit. */
    private fun TestScope.importOneGameWhileAnnsRequestStillWaits() {
        import.choosePlatform(ImportPlatform.PlayStation)
        runCurrent()
        import.search.onSearch("from 1 to 1")
        advanceTimeBy(1.seconds)
        import.toggle(1)
        import.next()
        import.answer(LibraryStatus.Backlog)
        import.next()
        advanceTimeBy(1.seconds)
        import.startImport()
        runCurrent()
        assertEquals("token-bob", server.sent.last().token)
    }

    /**
     * The answer of an ended run comes while the next run's batch of the same game is on its way. A change the player
     * confirms meanwhile must then stand, whatever that next batch answers.
     */
    private fun TestScope.assertTheChangeStandsAfterBothAnswers(
        user: String,
        ended: CompletableDeferred<Unit>,
        current: CompletableDeferred<Unit>,
    ) {
        ended.complete(Unit)
        runCurrent()
        launch { library.readGame(1L) }
        runCurrent()
        library.setStatus(1L, LibraryStatus.Playing)
        runCurrent()
        val told = library.memory.value.importRevision
        current.complete(Unit)
        advanceUntilIdle()

        assertTrue(library.memory.value.importRevision > told, "the batch on its way was still waited for")
        assertEquals("playing", server.library(user)[1L])
        assertEquals(
            GameStanding.InCollection(LibraryStatus.Playing),
            library.memory.value.games[1L]
                ?.standing,
        )
    }

    @Test
    fun aLateAnswerOfAnnsBatchEndsNothingOfBobsBatchOfTheSameGame() =
        test {
            val anns = CompletableDeferred<Unit>()
            val bobs = CompletableDeferred<Unit>()
            server.batches += Batch.SaveThenHold(anns)
            server.batches += Batch.SaveThenHold(bobs)
            open()
            pickAndImport(1..1)
            runCurrent()
            sessionEndsByItself()
            sessions.signedIn(tokens(BOB))
            runCurrent()
            importOneGameWhileAnnsRequestStillWaits()

            assertTheChangeStandsAfterBothAnswers(BOB, anns, bobs)
        }

    @Test
    fun aLateAnswerOfAnEndedRunEndsNothingOfTheNextRunOfTheSameAccount() =
        test {
            val first = CompletableDeferred<Unit>()
            val second = CompletableDeferred<Unit>()
            server.batches += Batch.SaveThenHold(first)
            server.batches += Batch.SaveThenHold(second)
            open()
            pickAndImport(1..1)
            runCurrent()
            sessionEndsByItself()
            sessions.signedIn(tokens(ANN))
            runCurrent()
            import.saveRest()
            runCurrent()

            assertTheChangeStandsAfterBothAnswers(ANN, first, second)
        }
}
