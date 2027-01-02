// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ListRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.time.Duration.Companion.hours

/** The date a stored row carries to a page: a shelf row has the entry's, and a list row has the list item's. */
class AddedDateTest {
    @Test
    fun aShelfReadsTheEntrysDateAndAListReadsTheListItemsDateForTheSameGame() =
        harnessTest { harness ->
            val enteredLibrary = harness.clock.now()
            harness.backend.serverSetStatus(1, "playing")
            harness.pass(2.hours)
            harness.backend.serverCreateList(LIST_A, "Co-op")
            val joinedList = harness.clock.now()
            harness.backend.serverAddToList(LIST_A, 1)
            harness.backend.serverAddToList(LIST_A, 2)
            assertNotEquals(enteredLibrary, joinedList)
            harness.signInAndSync()

            val shelfRow =
                harness.repository
                    .page()
                    .value()
                    .items
                    .single()
            assertEquals(enteredLibrary, shelfRow.addedAt, "the shelf says when the game entered the library")

            val listRows =
                harness.repository
                    .listGames(ListRequest(LIST_A, LibrarySort.Added, null, null))
                    .value()
                    .page.items
                    .associateBy { it.gameId }
            assertEquals(joinedList, listRows.getValue(1).addedAt, "the list says when the game joined it")
            assertEquals(GameStanding.NotInLibrary, listRows.getValue(2).standing)
            assertEquals(joinedList, listRows.getValue(2).addedAt, "a game not in the library keeps its list date")
        }

    @Test
    fun aGameThatCrossedFromTheWishlistIsDatedByTheCrossing() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(3, "wishlist")
            harness.pass(1.hours)
            harness.backend.serverSetStatus(3, "completed")
            val crossed = harness.clock.now()
            harness.signInAndSync()

            val row =
                harness.repository
                    .page(status = null)
                    .value()
                    .items
                    .single()
            assertEquals(crossed, row.addedAt)
        }

    @Test
    fun aWishlistedGameCrossedToTheCollectionOfflineIsDatedByTheCrossingAndSortsAsTheNewest() =
        harnessTest { harness ->
            val wishlisted = harness.clock.now()
            harness.backend.serverSetStatus(1, "wishlist")
            harness.pass(1.hours)
            harness.backend.serverSetStatus(2, "playing")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.hours)
            harness.goOffline()

            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()
            val crossed = harness.clock.now()

            val rows =
                harness.repository
                    .page()
                    .value()
                    .items
            assertEquals(listOf(1L, 2L), rows.map { it.gameId }, "the crossing is the newest in Recently added")
            assertEquals(crossed, rows.first().addedAt, "the collection's date is the crossing's, not the wishlist's")
            assertNotEquals(wishlisted, rows.first().addedAt)
            assertEquals(
                wishlisted.toEpochMilliseconds(),
                harness.entry(1)?.serverAddedAt,
                "what the server holds is kept for a revert",
            )
        }

    @Test
    fun aCollectionGameMovedToTheWishlistOfflineIsDatedByTheMove() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.hours)
            harness.goOffline()

            harness.repository.setStatus(1, LibraryStatus.Wishlist)
            harness.settle()
            val moved = harness.clock.now()

            val row =
                harness.repository
                    .page(wishlist = true)
                    .value()
                    .items
                    .single()
            assertEquals(moved, row.addedAt)
        }

    @Test
    fun aStatusChangeInsideTheCollectionKeepsTheDateOffline() =
        harnessTest { harness ->
            val added = harness.clock.now()
            harness.backend.serverSetStatus(1, "playing")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.hours)
            harness.goOffline()

            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()

            assertEquals(
                added,
                harness.repository
                    .page()
                    .value()
                    .items
                    .single()
                    .addedAt,
            )
        }

    @Test
    fun theServersDateReplacesTheLocalOneOnceTheCrossingIsSent() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "wishlist")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.hours)
            harness.goOffline()
            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()
            harness.pass(1.hours)
            harness.goOnline()
            harness.repository.refreshNow()
            harness.settle()

            val row =
                harness.repository
                    .page()
                    .value()
                    .items
                    .single()
            assertEquals(harness.entry(1)?.serverAddedAt, row.addedAt.toEpochMilliseconds())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aCrossingTakenBackBeforeTheSyncKeepsTheServersDateAlsoOnline() =
        harnessTest { harness ->
            val wishlisted = harness.clock.now()
            harness.backend.serverSetStatus(1, "wishlist")
            harness.pass(1.hours)
            harness.backend.serverSetStatus(3, "wishlist")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.hours)
            harness.goOffline()

            harness.repository.setStatus(1, LibraryStatus.Completed)
            harness.settle()
            harness.repository.setStatus(1, LibraryStatus.Wishlist)
            harness.settle()

            assertEquals(0, harness.pendingRows().size, "the two changes cancel out, nothing is sent")
            assertEquals(wishlisted.toEpochMilliseconds(), harness.entry(1)?.addedAt, "the server's date is back")
            val wishlist =
                harness.repository
                    .page(wishlist = true)
                    .value()
                    .items
            assertEquals(listOf(3L, 1L), wishlist.map { it.gameId }, "Recently added: game 1 is the older one again")
            assertEquals(wishlisted, wishlist.last().addedAt)

            harness.goOnline()
            harness.repository.refreshNow()
            harness.settle()
            assertEquals(
                wishlisted,
                harness.repository
                    .page(wishlist = true)
                    .value()
                    .items
                    .last()
                    .addedAt,
            )
        }

    @Test
    fun aGameRemovedAndAddedBackWithTheSameStatusBeforeTheSyncKeepsTheServersDate() =
        harnessTest { harness ->
            val added = harness.clock.now()
            harness.backend.serverSetStatus(1, "playing")
            harness.pass(1.hours)
            harness.backend.serverSetStatus(2, "playing")
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.hours)
            harness.goOffline()

            harness.repository.removeFromCollection(1)
            harness.settle()
            harness.repository.setStatus(1, LibraryStatus.Playing)
            harness.settle()

            suspend fun assertKeepsTheDate() {
                val rows =
                    harness.repository
                        .page()
                        .value()
                        .items
                assertEquals(listOf(2L, 1L), rows.map { it.gameId }, "Recently added keeps game 1 the older one")
                assertEquals(added, rows.last().addedAt)
            }
            assertKeepsTheDate()
            // The add is still sent, so that the server clears a log this device may never have seen.
            assertEquals(1, harness.pendingRows().size)
            syncNow(harness)
            assertEquals(0, harness.pendingRows().size)
            assertKeepsTheDate()
        }

    @Test
    fun aGameTakenOffAListAndPutBackBeforeTheSyncKeepsTheServersListDate() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Co-op")
            val joined = harness.clock.now()
            harness.backend.serverAddToList(LIST_A, 1)
            harness.pass(1.hours)
            harness.backend.serverAddToList(LIST_A, 2)
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.pass(2.hours)
            harness.goOffline()

            harness.repository.setOnList(LIST_A, 1, false)
            harness.settle()
            harness.repository.setOnList(LIST_A, 1, true)
            harness.settle()

            assertEquals(0, harness.pendingRows().size)
            val rows =
                harness.repository
                    .listGames(ListRequest(LIST_A, LibrarySort.Added, null, null))
                    .value()
                    .page.items
            assertEquals(listOf(1L, 2L), rows.map { it.gameId }, "the list's order is the order of joining")
            assertEquals(joined, rows.first().addedAt)
        }

    @Test
    fun aGameTakenOffAListIsNotOnThePageWhileTheRemovalWaitsToBeSent() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Co-op")
            harness.backend.serverAddToList(LIST_A, 1)
            harness.signInAndSync()
            harness.repository.readGame(1)
            harness.goOffline()

            harness.repository.setOnList(LIST_A, 1, false)
            harness.settle()

            // The phone reads its own store, where the removal is already written, so no page holds a date to replace.
            assertEquals(1, harness.pendingRows().size)
            assertEquals(emptyList(), harness.listGameIds(LIST_A))
        }
}
