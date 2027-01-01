// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** A file that is to be written over games of the library: what the review says of it, and what is never sent twice. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportWriteOverTest : ImportFixture() {
    private val statuses get() = state.rows.map { it.status }

    @Test
    fun aGameToBeWrittenOverShowsTheStatusThatWillBeSaved() =
        test {
            open()
            (1L..4L).forEach { server.library(ANN)[it] = "playing" }
            paste(
                listOf(
                    row(1, status = LibraryStatus.Completed).copy(statusFromFile = true),
                    // The file names no status.
                    row(2).copy(hours = 3.0),
                    // The server keeps the status of a game in the collection when the file says wishlist.
                    row(3, status = LibraryStatus.Wishlist).copy(statusFromFile = true),
                    row(4, status = LibraryStatus.Completed).copy(statusFromFile = true),
                ),
            )
            // A status chosen for a game in the collection is not sent, as one chosen before it got there.
            import.change(4, LibraryStatus.Dropped)
            val kept = List(4) { LibraryStatus.Playing }
            assertEquals(kept, statuses)

            import.listSteps.replaceExisting(true)
            val written =
                listOf(LibraryStatus.Completed, LibraryStatus.Playing, LibraryStatus.Playing, LibraryStatus.Completed)
            assertEquals(written, statuses)

            import.listSteps.replaceExisting(false)
            assertEquals(kept, statuses)
        }

    @Test
    fun aRunThatSendsNoGameOfTheLibraryAsksForNoReplace() =
        test {
            open()
            (1L..2L).forEach { server.library(ANN)[it] = "playing" }
            paste(listOf(row(1), row(2).copy(notes = "From the file"), row(3).copy(notes = "From the file")))
            import.listSteps.replaceExisting(true)
            // The one game of the library that the file says something about is left out, and the choice goes with it.
            import.change(2, null)

            import.startImport()
            advanceUntilIdle()

            val batch = server.sent.single()
            assertEquals(listOf(3L), batch.ids)
            assertEquals("fill", batch.mode)
        }

    @Test
    fun aWrittenStatusStaysWhileAnotherGameIsChecked() =
        test {
            open()
            server.library(ANN)[1] = "playing"
            paste(listOf(row(1, status = LibraryStatus.Completed).copy(statusFromFile = true), row(2)))
            import.listSteps.replaceExisting(true)
            import.search.onSearch("from 3 to 3")
            advanceUntilIdle()
            server.standingsGate = CompletableDeferred()

            import.listSteps.changeGame(2, 3)
            runCurrent()

            assertTrue(state.checking)
            assertEquals(LibraryStatus.Completed, statuses.first())
        }

    /**
     * Moves game 1 off the wishlist and adds game 2, both answers lost, then saves the rest a day later. With [isPutBack]
     * the player has put game 1 back on the wishlist by then.
     */
    private fun TestScope.saveTheRestOfALostMove(isPutBack: Boolean) {
        server.library(ANN)[1] = "wishlist"
        server.batches += List(3) { Batch.SaveAndDrop }
        val wished = row(1, status = LibraryStatus.Wishlist).copy(statusFromFile = true, notes = "From the file")
        paste(listOf(wished, row(2)))
        // The choice to replace has no game left once the one on the wishlist is to be moved.
        import.listSteps.replaceExisting(true)
        import.change(1, LibraryStatus.Completed)
        import.startImport()
        advanceUntilIdle()
        assertEquals("fill" to listOf(1L), server.sent.first().let { it.mode to it.fromWishlist })
        assertEquals("completed", server.library(ANN)[1])
        if (isPutBack) server.library(ANN)[1] = "wishlist"
        server.now = "2026-12-30T11:00:00Z"
        server.sent.clear()

        import.saveRest()
        advanceUntilIdle()

        // The added game goes again, as filling leaves a game that is there as it is.
        assertEquals(listOf(2L), server.sent.single().ids)
        assertEquals(ImportStep.Done, state.step)
        assertEquals(listOf(1), state.unsure.map { it.id })
        assertEquals(Triple(0, 1, 0), Triple(state.imported, state.foundAgain, state.notImported))
    }

    @Test
    fun saveTheRestMovesNoGameOffTheWishlistThatThePlayerPutBack() =
        test {
            open()

            saveTheRestOfALostMove(isPutBack = true)

            assertEquals("wishlist", server.library(ANN)[1])
        }

    @Test
    fun aLostMoveOffTheWishlistThatWasSavedIsListedAsUnsure() =
        test {
            open()

            saveTheRestOfALostMove(isPutBack = false)

            assertEquals("completed", server.library(ANN)[1])
        }

    /** Writes a file over 100 games and adds 50, where the answer for the first batch, the 100, is lost. */
    private fun TestScope.loseTheAnswerOfGamesWrittenOver() {
        (1L..100L).forEach { server.library(ANN)[it] = "playing" }
        server.batches += List(3) { Batch.SaveAndDrop }
        paste((1..150).map { row(it).copy(notes = "From the file") })
        import.listSteps.replaceExisting(true)
        import.startImport()
        advanceUntilIdle()
        assertEquals(ImportStep.Stopped, state.step)
        server.sent.clear()
    }

    private fun assertOnlyTheRestWasSent() {
        val batch = server.sent.single()
        assertEquals((101L..150L).toList(), batch.ids)
        assertEquals("replace", batch.mode)
        assertEquals(ImportStep.Done, state.step)
        assertEquals((1..100).toList(), state.unsure.map { it.id })
        assertEquals(50, state.imported)
        assertEquals(Triple(0, 0, 0), Triple(state.already, state.foundAgain, state.notImported))
    }

    @Test
    fun saveTheRestADayLaterWritesOverNoGameWhoseAnswerWasLost() =
        test {
            open()
            loseTheAnswerOfGamesWrittenOver()
            server.now = "2026-12-30T11:00:00Z"

            import.saveRest()
            advanceUntilIdle()

            assertOnlyTheRestWasSent()
        }

    @Test
    fun anImportTheServerClosedWritesOverNoGameWhoseAnswerWasLost() =
        test {
            open()
            loseTheAnswerOfGamesWrittenOver()
            server.batches += Batch.Refuse(HttpStatusCode.Conflict, "import_closed")
            import.saveRest()
            advanceUntilIdle()
            val lostId = server.sent.single().importId
            server.sent.clear()

            import.saveRest()
            advanceUntilIdle()

            assertNotEquals(lostId, server.sent.first().importId)
            assertOnlyTheRestWasSent()
        }
}
