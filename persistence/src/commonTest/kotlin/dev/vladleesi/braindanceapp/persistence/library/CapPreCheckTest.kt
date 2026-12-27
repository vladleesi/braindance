// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryLimits
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals

/** A change past a cap the device already knows is refused before it is queued, with the web's copy and numbers. */
class CapPreCheckTest {
    private fun Harness.refusedWith() = (repository.notice.value?.content as? LibraryNoticeContent.Failed)?.failure

    @Test
    fun aGamePastTheLibraryCapIsRefusedAndNotQueued() =
        harnessTest { harness ->
            harness.backend.limits = LibraryLimits(games = 2, lists = 5, gamesPerList = 5, listGamesTotal = 5)
            harness.signInAndSync()
            listOf(1L, 2L, 3L).forEach { harness.repository.readGame(it) }
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.repository.setStatus(2, LibraryStatus.Wishlist)

            harness.repository.setStatus(3, LibraryStatus.Playing)
            harness.settle()

            assertEquals(LibraryFailure.LibraryFull(2), harness.refusedWith())
            assertEquals(2, harness.pendingRows().size)
            assertEquals(null, harness.entry(3))
            assertEquals(
                false,
                harness.repository.memory.value.games[3]
                    ?.standing is GameStanding.InCollection,
            )
        }

    @Test
    fun aListPastTheListCapIsRefused() =
        harnessTest { harness ->
            harness.backend.limits = LibraryLimits(games = 5, lists = 1, gamesPerList = 5, listGamesTotal = 5)
            harness.signInAndSync()
            harness.repository.createList("One", null)
            harness.settle()

            harness.repository.createList("Two", null)
            harness.settle()

            assertEquals(LibraryFailure.ListLimit(1), harness.refusedWith())
            assertEquals(1, harness.pendingRows().size)
            assertEquals(
                1,
                harness.repository.memory.value.summary
                    ?.lists
                    ?.size,
            )
        }

    @Test
    fun aGamePastTheCapOfOneListIsRefusedAndNamesTheList() =
        harnessTest { harness ->
            harness.backend.limits = LibraryLimits(games = 5, lists = 5, gamesPerList = 1, listGamesTotal = 5)
            harness.signInAndSync()
            val id = harness.repository.createList("Mine", null)
            harness.settle()
            harness.repository.readGame(1)
            harness.repository.readGame(2)
            harness.repository.setOnList(id, 1, true)

            harness.repository.setOnList(id, 2, true)
            harness.settle()

            assertEquals(LibraryFailure.ListFull("Mine", 1), harness.refusedWith())
            assertEquals(null, harness.item(id, 2))
        }

    @Test
    fun aGamePastTheCapOfAllListsIsRefused() =
        harnessTest { harness ->
            harness.backend.limits = LibraryLimits(games = 5, lists = 5, gamesPerList = 5, listGamesTotal = 1)
            harness.signInAndSync()
            val first = harness.repository.createList("One", null)
            val second = harness.repository.createList("Two", null)
            harness.settle()
            harness.repository.readGame(1)
            harness.repository.setOnList(first, 1, true)

            harness.repository.setOnList(second, 1, true)
            harness.settle()

            assertEquals(LibraryFailure.ListItemsFull(1), harness.refusedWith())
            assertEquals(null, harness.item(second, 1))
        }
}
