// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.analytics.failingAnalytics
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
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

/** Picking games, the review before an import, and what the page says once it is in. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportViewModelTest : ImportFixture() {
    private fun kinds() = state.rows.associate { it.game.id to it.kind }

    private fun posts() = server.requests.filter { it.startsWith("POST v1/me/library/imports/games") }

    private fun event(games: String) = "library_import" to mapOf("import_source" to "picks", "games" to games)

    @Test
    fun threePickedGamesGoInAsOneBatchAndAreCounted() =
        test {
            open()
            pick(1..3)
            review()
            assertEquals(listOf(1, 2, 3), state.rows.map { it.game.id })
            assertEquals(emptyList<String>(), posts(), "nothing is saved before Import")

            import.startImport()
            advanceUntilIdle()

            val batch = server.sent.single()
            assertEquals(listOf(1L, 2L, 3L), batch.ids)
            assertEquals(listOf("backlog", "backlog", "backlog"), batch.statuses)
            assertEquals("picks" to "fill", batch.source to batch.mode)
            assertEquals("2026-12-29T10:00:00Z", batch.startedAt)
            assertEquals(ImportStep.Done, state.step)
            assertEquals(3, state.imported)
            assertEquals(listOf(event("1-9")), analytics.reported)
        }

    @Test
    fun aGameInTheCollectionCannotBePickedAndAWishlistGameSaysThatItMoves() =
        test {
            server.library(ANN)[1] = "completed"
            server.library(ANN)[2] = "wishlist"
            open()
            pick(1..3)

            assertEquals(listOf(2, 3), state.picks.map { it.id })
            assertEquals(GameStanding.InCollection(LibraryStatus.Completed), state.standings[1])
            review()

            assertEquals(listOf(true, false), state.rows.map { it.leavesWishlist })
            import.startImport()
            advanceUntilIdle()
            assertEquals(listOf(2L), server.sent.single().fromWishlist)
            assertEquals("backlog", server.library(ANN)[2])
        }

    @Test
    fun keepingAWishlistGameOnTheWishlistAsksForNothing() =
        test {
            server.library(ANN)[2] = "wishlist"
            open()
            pick(2..2)
            review(LibraryStatus.Wishlist)

            assertEquals(mapOf(2 to ImportRowKind.Owned), kinds())
            import.startImport()
            advanceUntilIdle()
            assertEquals(ImportStep.Review, state.step)
            assertEquals(emptyList<String>(), posts())
        }

    @Test
    fun aGameGetsItsOwnStatusOrIsLeftOut() =
        test {
            open()
            pick(1..3)
            review()
            import.change(1, LibraryStatus.Completed)
            import.change(2, null)
            assertEquals(ImportRowKind.LeftOut, kinds()[2])
            import.startImport()
            advanceUntilIdle()

            assertEquals(listOf(1L, 3L), server.sent.single().ids)
            assertEquals(listOf("completed", "backlog"), server.sent.single().statuses)
        }

    @Test
    fun aGamePutBackGoesInWithTheOneAnswer() =
        test {
            open()
            pick(1..1)
            review()
            import.change(1, null)
            import.startImport()
            advanceUntilIdle()
            assertEquals(ImportStep.Review, state.step, "nothing left to import")

            import.putBack(1)
            import.startImport()
            advanceUntilIdle()
            assertEquals(listOf("backlog"), server.sent.single().statuses)
        }

    @Test
    fun picksStayAcrossStepsAndSearches() =
        test {
            open()
            pick(1..2)
            import.search.onSearch("from 7 to 8")
            advanceUntilIdle()
            import.next()
            import.back()
            import.back()
            import.choosePlatform(ImportPlatform.Xbox)
            advanceUntilIdle()

            assertEquals(listOf(1, 2), state.picks.map { it.id })
        }

    @Test
    fun continueWaitsForAPickAndAnAnswer() =
        test {
            open()
            import.choosePlatform(ImportPlatform.Steam)
            advanceUntilIdle()
            import.next()
            assertEquals(ImportStep.Pick, state.step)
            import.toggle(1)
            import.next()
            import.next()
            assertEquals(ImportStep.Where, state.step)
        }

    @Test
    fun thePopularListFallsBackToThePopularGamesOfAllTimeAndThenToSearch() =
        test {
            server.platformListFails = true
            server.standingsFail = true
            open()
            import.choosePlatform(ImportPlatform.PlayStation)
            advanceUntilIdle()
            assertEquals(501, state.popular?.first()?.id)
            assertEquals(24, state.popular?.size)
            assertTrue(state.popularOfAll, "the list is not the platform's")

            server.allTimeFails = true
            import.back()
            import.choosePlatform(ImportPlatform.Xbox)
            advanceUntilIdle()
            assertNull(state.popular)
            assertTrue(state.popularFailed)

            pick(1..2)
            assertEquals(listOf(1, 2), state.picks.map { it.id })
            review()
            import.startImport()
            advanceUntilIdle()
            assertEquals(emptyList<Long>(), server.sent.single().fromWishlist)
        }

    @Test
    fun gamesWithoutAPlatformGetThePopularGamesOfAllTime() =
        test {
            open()
            import.choosePlatform(ImportPlatform.Elsewhere)
            advanceUntilIdle()

            assertEquals(501, state.popular?.first()?.id)
            assertTrue(server.requests.none { "games/popular" in it })
        }

    @Test
    fun theReviewSaysWhoCanSeeTheGames() =
        test {
            open()
            pick(1..1)
            import.next()
            import.answer(LibraryStatus.Backlog)
            val cases =
                listOf(
                    Profile(public = false) to (ImportAudience.OnlyYou to ImportAudience.OnlyYou),
                    Profile(hidden = true) to (ImportAudience.OnlyYou to ImportAudience.OnlyYou),
                    Profile() to (ImportAudience.Everyone to ImportAudience.Everyone),
                    Profile(games = false) to (ImportAudience.OnlyYou to ImportAudience.Everyone),
                    Profile(wishlist = false) to (ImportAudience.Everyone to ImportAudience.OnlyYou),
                    null to (ImportAudience.Unknown to ImportAudience.Unknown),
                )
            for ((profile, audiences) in cases) {
                // Changed elsewhere before the review opens.
                server.profile = profile?.json
                import.next()
                advanceUntilIdle()
                assertEquals(audiences, state.collectionAudience to state.wishlistAudience, "$profile")
                import.back()
            }
        }

    @Test
    fun aLibraryWithoutRoomTakesNothing() =
        test {
            for (gameId in 1001L..5998L) server.library(ANN)[gameId] = "backlog"
            server.library(ANN)[5999] = "wishlist"
            open()
            pick(1..3)
            review()

            assertEquals(4999, state.held)
            assertEquals(2, state.overBy)
            import.startImport()
            advanceUntilIdle()
            assertEquals(emptyList<String>(), posts())

            import.change(1, null)
            import.change(2, null)
            assertEquals(0, state.overBy)
        }

    @Test
    fun aGamePutOffIsCountedOnceItIsIn() =
        test {
            server.deferOnce += 10L
            open()
            pickAndImport(1..10)
            advanceUntilIdle()

            assertEquals(9, state.imported)
            assertEquals(listOf<String?>(null), state.failed.map { it.code })
            assertEquals(emptyList(), analytics.reported, "not while a game can still be tried")

            import.retryPostponed()
            advanceUntilIdle()

            assertEquals(listOf(10L), server.sent.last().ids)
            assertEquals(server.sent.first().importId, server.sent.last().importId)
            assertEquals(10, state.imported)
            assertEquals(listOf(event("10-99")), analytics.reported)
        }

    @Test
    fun leavingTheResultCountsWhatIsInOnce() =
        test {
            server.deferOnce += 10L
            open()
            pickAndImport(1..10)
            advanceUntilIdle()

            import.leftDone()
            import.leftDone()
            import.retryPostponed()
            advanceUntilIdle()

            assertEquals(listOf(event("1-9")), analytics.reported)
        }

    @Test
    fun stoppingHereWaitsForTheGamesPutOffBeforeItCounts() =
        test {
            server.deferOnce += 10L
            open()
            server.batches += listOf(Batch.Save, Batch.Refuse(HttpStatusCode.BadRequest, "invalid_request"))
            pickAndImport(1..150)
            advanceUntilIdle()

            import.stopHere()

            assertEquals(emptyList(), analytics.reported)
            import.retryPostponed()
            advanceUntilIdle()
            assertEquals(listOf(event("100-999")), analytics.reported)
        }

    @Test
    fun aLibraryLeftOpenShowsTheGamesAsTheyAreSaved() =
        test {
            open()
            val page = LibraryViewModel(LibrarySection.All, library).apply { load() }
            advanceUntilIdle()
            assertEquals(
                0,
                page.state.value.pager
                    ?.total,
            )

            pickAndImport(1..3)
            advanceUntilIdle()

            assertEquals(
                3,
                page.state.value.summary
                    ?.collectionTotal,
            )
            assertEquals(
                listOf(1L, 2L, 3L),
                page.state.value.pager
                    ?.items
                    ?.map { it.gameId },
            )
        }

    @Test
    fun aListLeftOpenShowsTheNewCounts() =
        test {
            open()
            val page = LibraryListViewModel("4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b", library).apply { load() }
            advanceUntilIdle()

            pickAndImport(1..3)
            advanceUntilIdle()

            assertEquals(
                3,
                page.state.value.summary
                    ?.collectionTotal,
            )
        }

    @Test
    fun theReviewSaysItIsCheckingWhenItReadsAgain() =
        test {
            open()
            pick(1..3)
            review()

            import.refresh()

            assertTrue(state.checking)
        }

    @Test
    fun nothingIsSentWhileTheReviewIsStillChecking() =
        test {
            open()
            pick(1..3)
            server.standingsGate = CompletableDeferred()
            import.next()
            import.answer(LibraryStatus.Backlog)
            import.next()
            runCurrent()

            import.startImport()
            runCurrent()

            assertEquals(ImportStep.Review, state.step)
            assertEquals(emptyList(), server.sent)
        }

    @Test
    fun theReviewReadsAgainWhereThePicksStand() =
        test {
            open()
            pick(1..3)
            server.library(ANN)[2L] = "backlog"

            review()

            assertEquals(listOf(ImportRowKind.Add, ImportRowKind.Owned, ImportRowKind.Add), state.rows.map { it.kind })
        }

    @Test
    fun picksTheReviewCannotCheckAreUnknownRatherThanAsTheySearched() =
        test {
            open()
            pick(1..3)
            server.standingsFail = true

            review()

            assertEquals(emptyList(), (1..3).filter { it in state.standings })
        }

    @Test
    fun aGamePickedAgainStartsWithoutWhatTheReviewSaidAboutIt() =
        test {
            open()
            pick(1..2)
            review()
            import.change(1, null)

            import.back()
            import.back()
            import.toggle(1)
            import.toggle(1)
            review()

            assertEquals(listOf(ImportRowKind.Add, ImportRowKind.Add), state.rows.map { it.kind })
        }

    @Test
    fun anImportThatChangedNothingIsNotCounted() =
        test {
            server.standingsFail = true
            server.library(ANN)[1] = "completed"
            open()
            pickAndImport(1..1)
            advanceUntilIdle()
            import.leave()

            assertEquals(ImportStep.Platform, state.step)
            assertEquals(emptyList(), analytics.reported)
        }

    @Test
    fun aCountingServiceThatFailsDisturbsNothing() =
        test {
            counting = failingAnalytics()
            open()
            pickAndImport(1..3)
            advanceUntilIdle()

            assertEquals(ImportStep.Done, state.step)
            assertEquals(3, state.imported)
        }

    @Test
    fun importsThatAreOffShowAsClosedAndNothingIsSent() =
        test {
            open()
            pick(1..1)
            review()
            server.open = false
            import.startImport()
            advanceUntilIdle()

            assertEquals(ImportGate.Closed, state.gate)
            assertEquals(emptyList<String>(), posts())
        }

    @Test
    fun aGuestIsAskedToSignIn() =
        test {
            open(user = null)

            assertEquals(ImportGate.Guest, state.gate)
            assertEquals(emptyList<String>(), server.requests)
        }

    private data class Profile(
        val public: Boolean = true,
        val games: Boolean = true,
        val wishlist: Boolean = true,
        val hidden: Boolean = false,
    ) {
        val json =
            """{"handle":"ann","display_name":null,"bio":null,"public_profile":$public,"show_games":$games,""" +
                """"show_wishlist":$wishlist,"hidden":$hidden}"""
    }

    @Test
    fun aReviewThatCouldNotCheckEveryPickAsksForNoMove() =
        test {
            server.library(ANN)[1L] = "wishlist"
            open()
            pick(1..150)
            server.standingsLeft = 1

            review()

            assertTrue(state.rows.none { it.leavesWishlist })
            import.startImport()
            advanceUntilIdle()
            assertEquals(emptyList(), server.sent.flatMap { it.fromWishlist })
        }

    @Test
    fun anOlderReadOfStandingsChangesNothingInTheReview() =
        test {
            server.library(ANN)[1L] = "wishlist"
            open()
            pick(1..3)
            val older = CompletableDeferred<Unit>()
            server.standingsGate = older
            // The picker asks again, and the answer is slower than the review's own.
            import.refresh()
            runCurrent()
            server.library(ANN).remove(1L)
            import.next()
            import.answer(LibraryStatus.Backlog)
            import.next()
            runCurrent()

            older.complete(Unit)
            runCurrent()

            assertTrue(state.rows.none { it.leavesWishlist })
            // Nor does the picker go back to what it said.
            import.back()
            import.back()
            assertEquals(GameStanding.NotInLibrary, state.standings[1])
            import.next()
            import.next()
            runCurrent()
            import.startImport()
            advanceUntilIdle()
            assertEquals(emptyList(), server.sent.flatMap { it.fromWishlist })
        }

    @Test
    fun aGameAlreadyInTheLibraryShowsTheStatusItHas() =
        test {
            open()
            pick(1..3)
            // Another device completes one of the picks meanwhile.
            server.library(ANN)[2L] = "playing"

            review(LibraryStatus.Backlog)

            assertEquals(
                listOf(LibraryStatus.Backlog, LibraryStatus.Playing, LibraryStatus.Backlog),
                state.rows.map { it.status },
            )
            import.startImport()
            advanceUntilIdle()
            assertEquals(2 to 1, state.imported to state.already)
        }

    @Test
    fun anOpenPageReadsOnceAfterABatchAndKeepsWhatItShowsMeanwhile() =
        test {
            server.library(ANN)[9L] = "backlog"
            open()
            val page = LibraryViewModel(LibrarySection.All, library).apply { load() }
            advanceUntilIdle()
            pick(1..3)
            review()
            server.requests.clear()
            val shelf = CompletableDeferred<Unit>()
            server.shelfGate = shelf

            import.startImport()
            // Time stands still while the shelf waits, so that its read does not run into its limit.
            runCurrent()

            assertEquals(
                listOf(9L),
                page.state.value.pager
                    ?.items
                    ?.map { it.gameId },
            )
            shelf.complete(Unit)
            runCurrent()
            assertEquals(
                4,
                page.state.value.pager
                    ?.items
                    ?.size,
            )
            val reads = server.requests.map { it.substringBeforeLast(' ') }
            assertEquals(1, reads.count { it == "GET v1/me/library" })
            assertEquals(1, reads.count { it == "GET v1/me/library/overview" })
        }

    @Test
    fun nothingAboutTheLibraryIsGivenOutOnceTheSessionEnded() =
        test {
            open()
            pickAndImport(1..3)
            advanceUntilIdle()
            assertEquals(listOf(ImportPlace("backlog", 3)), state.places)

            sessionEndsByItself()
            advanceUntilIdle()

            assertEquals(ImportGate.SignedOut, state.gate)
            assertEquals(emptyList(), state.places)
        }

    @Test
    fun theTilesShowWhatIsOwnedAgainOnceTheSamePlayerIsBack() =
        test {
            server.library(ANN)[5L] = "completed"
            open()
            pick(1..3)
            sessionEndsByItself()

            signIn(ANN)

            assertTrue(state.standings[5] is GameStanding.InCollection)
            import.toggle(5)
            assertEquals(listOf(1, 2, 3), state.picks.map { it.id })
        }

    @Test
    fun aListThatFailsLateDoesNotHideThatTheNewerOneFailed() =
        test {
            open()
            val older = CompletableDeferred<Unit>()
            server.platformListGate = older
            server.platformListFails = true
            server.allTimeFails = true
            import.choosePlatform(ImportPlatform.Steam)
            runCurrent()
            import.back()
            import.choosePlatform(ImportPlatform.Xbox)
            runCurrent()
            assertTrue(state.popularFailed)

            older.complete(Unit)
            runCurrent()

            assertTrue(state.popularFailed)
        }

    @Test
    fun anOlderListThatFailsWhileTheNewerOneLoadsSaysNothing() =
        test {
            open()
            val older = CompletableDeferred<Unit>()
            server.platformListGate = older
            server.platformListFails = true
            server.allTimeFails = true
            import.choosePlatform(ImportPlatform.Steam)
            runCurrent()
            import.back()
            server.platformListGate = CompletableDeferred()
            server.platformListFails = false
            import.choosePlatform(ImportPlatform.Xbox)
            runCurrent()

            older.complete(Unit)
            runCurrent()

            assertFalse(state.popularFailed)
        }
}
