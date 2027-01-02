// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** What the player answers for a list, and what a change in its review asks of the server. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportAnswersTest : ImportFixture() {
    private val mixed
        get() = listOf(row(1), row(2, title = "Flaky 2"), row(3, title = "Twin 3"), row(4, title = "Lost"))

    /** The titles without a game, each with whether the player left it out. */
    private val open get() = state.questions.map { it.title to it.leftOut }

    /** Whether a game of the review has not been looked up in the library. */
    private val unchecked get() = state.rows.any { it.game.id !in state.standings }

    private fun TestScope.search(ids: IntRange) {
        import.search.onSearch("from ${ids.first} to ${ids.last}")
        advanceUntilIdle()
    }

    @Test
    fun theRestLeftOutAreTheTitlesToChooseFrom() =
        test {
            open()
            paste(mixed)

            import.listSteps.leaveRest()

            assertEquals(listOf<Pair<String?, Boolean>>("Flaky 2" to false, "Twin 3" to true, "Lost" to false), open)
            import.listSteps.lookUpAgain()
            advanceUntilIdle()
            import.next()
            advanceUntilIdle()
            assertEquals(listOf(1, 2), state.rows.map { it.game.id })
            assertEquals(listOf<Pair<String?, Boolean>>("Twin 3" to true, "Lost" to false), open)
        }

    @Test
    fun whatWasNotLookedUpIsNotLostByGoingBackAndOn() =
        test {
            open()
            paste(mixed)
            import.listSteps.leaveRest()

            import.back()
            import.listSteps.useRows("paste", mixed, isNewInput = false)
            advanceUntilIdle()
            import.next()
            advanceUntilIdle()

            assertEquals(listOf(1, 2), state.rows.map { it.game.id })
            assertEquals(listOf<Pair<String?, Boolean>>("Twin 3" to true, "Lost" to false), open)
        }

    /** A review of 250 games with a title nothing fits, and game 271 on the wishlist and at hand in the search. */
    private suspend fun TestScope.longReview() {
        open()
        server.library(ANN)[271] = "wishlist"
        paste((1..250).map { row(it) } + row(251, title = "Lost"))
        import.next()
        advanceUntilIdle()
        search(270..279)
        server.requests.clear()
    }

    private val standingsRead = "POST v1/me/library/standings token-$ANN"

    @Test
    fun aGameChangedInTheReviewIsTheOnlyOneReadAgain() =
        test {
            longReview()

            import.listSteps.changeGame(2, 271)
            advanceUntilIdle()

            assertEquals(listOf(standingsRead), server.requests)
            assertFalse(state.checking || unchecked)
            assertEquals(true, state.rows.single { it.game.id == 271 }.leavesWishlist)
            server.requests.clear()
            import.listSteps.choose(251, 272)
            advanceUntilIdle()
            assertEquals(listOf(standingsRead), server.requests)
            assertFalse(state.checking || unchecked)
            assertEquals(251, state.rows.size)
        }

    @Test
    fun aGameChangedWhileTheReviewIsReadIsReadOnceWithIt() =
        test {
            open()
            val gate = CompletableDeferred<Unit>()
            server.library(ANN)[271] = "wishlist"
            paste((1..250).map { row(it) } + row(251, title = "Twin 251"))
            search(270..279)
            import.listSteps.choose(251, 1251)
            server.requests.clear()
            server.standingsGate = gate
            import.next()
            runCurrent()

            import.listSteps.changeGame(2, 271)
            runCurrent()
            gate.complete(Unit)
            advanceUntilIdle()

            // Three hundreds of the review, and the one game it was changed to meanwhile.
            assertEquals(4, server.requests.count { it == standingsRead })
            assertEquals(1, server.requests.count { it.startsWith("GET v1/me/profile") })
            assertFalse(state.checking || unchecked)
            assertEquals(true, state.rows.single { it.game.id == 271 }.leavesWishlist)
        }

    @Test
    fun aReviewWithNothingInItIsReadWholeWhenATitleGetsAGame() =
        test {
            open()
            paste(listOf(row(1, title = "Lost")))
            import.next()
            advanceUntilIdle()
            search(70..79)
            server.requests.clear()

            import.listSteps.choose(1, 70)
            advanceUntilIdle()

            assertEquals(1, server.requests.count { it.startsWith("GET v1/me/profile") })
            assertFalse(state.checking || unchecked)
            assertEquals(1, state.newGames)
        }

    @Test
    fun aGameChangedKeepsTheStatusThePlayerGaveItsRow() =
        test {
            open()
            paste((1..4).map { row(it) })
            search(70..79)
            import.change(1, LibraryStatus.Completed)
            import.change(2, null)
            import.change(3, LibraryStatus.Playing)

            import.listSteps.changeGame(1, 70)
            import.listSteps.changeGame(2, 71)
            advanceUntilIdle()

            val status = { id: Int -> state.rows.single { it.game.id == id } }
            assertEquals(LibraryStatus.Completed, status(70).status)
            assertEquals(ImportRowKind.LeftOut, status(71).kind)
            // A row of the review already keeps what was said about it.
            import.listSteps.changeGame(3, 70)
            import.listSteps.changeGame(70, 70)
            advanceUntilIdle()
            assertEquals(LibraryStatus.Completed, status(70).status)
            assertEquals(2, status(70).imported?.plays)
        }

    @Test
    fun aBusyServerThatNamesNoPauseIsStillGivenASecond() =
        test {
            open()
            server.lookupQueue += Lookup.Refuse(HttpStatusCode.ServiceUnavailable, "import_busy", retryAfter = "0")

            paste(listOf(row(1)), isHeld = true)
            advanceTimeBy(900.milliseconds)

            assertEquals(1, server.lookups.size)
            advanceUntilIdle()
            assertEquals(2, server.lookups.size)
        }

    @Test
    fun theFiveMinutesOfATurnIncludeTheTimeTheRequestsTake() =
        test {
            open()
            val busy = Lookup.Refuse(HttpStatusCode.ServiceUnavailable, "import_busy", retryAfter = "3")
            server.lookupQueue += List(200) { Lookup.Slow(20.seconds, busy) }

            paste(listOf(row(1)))

            assertEquals(ImportStopReason.Other, state.stop)
            // 13 requests of 20 seconds with 3 between them, and one more that the five minutes end at.
            assertEquals(14, server.lookups.size)
        }
}
