// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryPage
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.OfflineLibrary
import dev.vladleesi.braindanceapp.data.library.ShelfEntry
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Instant

/** A phone's page over a sync that brings something while the player is far down the shelf. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryPhonePageTest : ViewModelTest() {
    private val fake = FakeLibraryRepository()
    private val sync = CompletableDeferred<Unit>()

    /** A repository whose overview read is a sync that moves the revision, as the phones' one does. */
    private val syncing =
        object : OfflineLibrary by fake {
            override suspend fun refreshSummary(maxAge: Duration?): LibraryRead<Unit> {
                sync.await()
                fake.setGames(emptyMap())
                return fake.refreshSummary(maxAge)
            }
        }

    private fun row(gameId: Long) =
        ShelfEntry(
            gameId,
            GameStanding.InCollection(LibraryStatus.Backlog),
            facts = null,
            addedAt = Instant.parse("2026-12-29T10:00:00Z"),
            readSequence = 0,
        )

    @Test
    fun aSyncThatEndsKeepsTheGamesThePlayerScrolledTo() =
        runTest(dispatcher) {
            fake.shelfPage = { request ->
                val first = if (request.cursor == null) 1L else 3L
                val next = "more".takeIf { request.cursor == null }
                LibraryRead.Value(LibraryPage(listOf(row(first), row(first + 1)), 4, next))
            }
            val page = LibraryViewModel(LibrarySection.All, syncing)
            page.load()
            page.revalidate()
            runCurrent()
            page.loadMore()
            runCurrent()

            page.revalidate()
            sync.complete(Unit)
            advanceUntilIdle()

            assertEquals(
                listOf(1L, 2L, 3L, 4L),
                page.state.value.pager
                    ?.items
                    ?.map { it.gameId },
            )
        }
}
