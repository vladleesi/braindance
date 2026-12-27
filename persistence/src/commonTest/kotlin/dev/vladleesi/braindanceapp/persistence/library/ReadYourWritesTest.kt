// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class ReadYourWritesTest {
    @Test
    fun aWriteShowsInMemoryAndPostsItsNoticeBeforeItReturns() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            val before = harness.repository.memory.value.summary

            harness.repository.setStatus(5, LibraryStatus.Playing)

            val memory = harness.repository.memory.value
            assertEquals(GameStanding.InCollection(LibraryStatus.Playing), memory.games[5]?.standing)
            assertEquals(checkNotNull(before).collectionTotal + 1, memory.summary?.collectionTotal)
            assertEquals(
                LibraryNoticeContent.AddedToStatus(LibraryStatus.Playing),
                harness.repository.notice.value
                    ?.content,
            )
            assertEquals(1, harness.repository.pending.value)
        }

    @Test
    fun aShelfReadRightAfterAWriteSeesIt() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.readGame(6)

            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.repository.setStatus(6, LibraryStatus.Wishlist)

            assertEquals(
                listOf(5L),
                harness.repository
                    .page()
                    .value()
                    .items
                    .map { it.gameId },
            )
            assertEquals(
                listOf(6L),
                harness.repository
                    .page(wishlist = true)
                    .value()
                    .items
                    .map { it.gameId },
            )
            assertEquals(
                1,
                harness.repository
                    .page(status = LibraryStatus.Playing)
                    .value()
                    .total,
            )
        }

    @Test
    fun aGameThatIsNotKnownYetIsReadBeforeTheWriteApplies() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(5, "backlog")
            harness.signInAndSync()

            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.settle()

            assertEquals(
                LibraryNoticeContent.MovedToStatus(LibraryStatus.Completed),
                harness.repository.notice.value
                    ?.content,
            )
            assertEquals("completed", harness.entry(5)?.status)
        }
}
