// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals

/** What library pages that are open, or were left, read while an import saves games. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportPagesTest : ImportFixture() {
    private fun posts() = server.requests.filter { it.startsWith("POST v1/me/library/imports/games") }

    private fun reads() = server.requests.count { it.startsWith("GET v1/me/library ") }

    private fun listReads() = server.requests.count { it.startsWith("GET v1/me/lists/") }

    private fun TestScope.opened(section: LibrarySection) =
        LibraryViewModel(section, library).apply {
            load()
            advanceUntilIdle()
            revalidate()
        }

    @Test
    fun onlyThePageOnTheScreenReadsWhileBatchesGoInAndAtMostOnceAtATime() =
        test {
            open()
            val left = opened(LibrarySection.All)
            val list = LibraryListViewModel(LIST, library).apply { load() }
            advanceUntilIdle()
            list.revalidate()
            left.hide()
            list.hide()
            val visible = opened(LibrarySection.Playing)
            pick(1..250)
            review()
            server.requests.clear()
            val shelf = CompletableDeferred<Unit>()
            server.shelfGate = shelf
            val later = CompletableDeferred<Unit>()
            server.batches += listOf(Batch.Save, Batch.Hold(later, Batch.Save))

            import.startImport()
            // Time stands still while the shelf waits, so that its read does not run into its limit.
            runCurrent()
            assertEquals(1, reads())
            later.complete(Unit)
            runCurrent()
            assertEquals(3, posts().size)
            assertEquals(1, reads(), "one read at a time")
            assertEquals(0, listReads())
            shelf.complete(Unit)
            runCurrent()

            assertEquals(2, reads(), "once more for the batches that came meanwhile")
            assertEquals(0, listReads())
            left.revalidate()
            list.revalidate()
            runCurrent()
            assertEquals(3, reads(), "a page left reads when it is shown again")
            assertEquals(1, listReads())
            visible.revalidate()
            runCurrent()
            assertEquals(3, reads())
        }

    @Test
    fun aPageShownAgainReadsWhileBatchesGoInAsBefore() =
        test {
            open()
            val page = opened(LibrarySection.All)
            val list = LibraryListViewModel(LIST, library).apply { load() }
            advanceUntilIdle()
            list.revalidate()
            page.hide()
            list.hide()
            page.revalidate()
            list.revalidate()
            advanceUntilIdle()
            server.requests.clear()

            pickAndImport(1..3)
            advanceUntilIdle()

            assertEquals(1 to 1, reads() to listReads())
        }

    @Test
    fun aListWhoseReadFailedReadsAgainWhenItIsShownAgain() =
        test {
            open()
            val list = LibraryListViewModel(LIST, library).apply { load() }
            advanceUntilIdle()
            list.revalidate()
            list.hide()
            server.requests.clear()

            // This server has no lists, so every read of one fails.
            list.revalidate()
            advanceUntilIdle()

            assertEquals(1, listReads())
        }

    @Test
    fun aPageWhoseReadFailedReadsAgainWhenItIsShownAgain() =
        test {
            server.library(ANN)[9L] = "backlog"
            open()
            server.shelfFails = true
            val page = opened(LibrarySection.All)
            page.hide()
            server.shelfFails = false

            page.revalidate()
            advanceUntilIdle()

            assertEquals(
                listOf(9L),
                page.state.value.pager
                    ?.items
                    ?.map { it.gameId },
            )
        }

    private companion object {
        const val LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
    }
}
