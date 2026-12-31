// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ShelfEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours

private const val IMPORTED_FROM_WISHLIST = 500L

/** A phone that is offline while the web app imports games into the same account. */
class ImportedElsewhereTest {
    @Test
    fun aHundredImportedGamesArriveOnceAndUnsentChangesSurvive() =
        // Pages of 40, so that the phone walks the feed in several.
        harnessTest(RunLimits(pageSize = 40)) { harness ->
            harness.backend.serverCreateList(LIST_A, "Co-op")
            harness.backend.serverSetStatus(IMPORTED_FROM_WISHLIST, "wishlist")
            harness.signInAndSync()

            harness.goOffline()
            harness.repository.readGame(IMPORTED_FROM_WISHLIST)
            harness.repository.setOnList(LIST_A, IMPORTED_FROM_WISHLIST, true)
            harness.pass(1.hours)
            val imported = (1L..99L) + IMPORTED_FROM_WISHLIST
            val importedAt = harness.clock.now()
            imported.forEach { harness.backend.serverSetStatus(it, "backlog") }
            harness.pass(1.hours)
            // The phone does not know of the import yet.
            harness.repository.setStatus(IMPORTED_FROM_WISHLIST, LibraryStatus.Completed)

            // It reads the feed while the server still refuses its changes.
            harness.backend.script = { route, _ -> if (route == "POST sync") Scripted.Status(409) else null }
            harness.repository.foreground()
            harness.pass(LONG_WAIT)
            assertEquals(2, harness.pendingRows().size)
            assertEquals(imported.size, harness.collection().size)
            assertEquals(LibraryStatus.Completed.apiName, harness.entry(IMPORTED_FROM_WISHLIST)?.status)
            assertEquals(true, harness.item(LIST_A, IMPORTED_FROM_WISHLIST)?.present)

            harness.goOnline()
            harness.repository.foreground()
            harness.pass(LONG_WAIT)

            val shown = harness.collection()
            assertEquals(imported.size, shown.size, "no game shows twice")
            assertEquals(imported.associateWith { importedAt }, shown.associate { it.gameId to it.addedAt })
            assertEquals(LibraryStatus.Completed.apiName, harness.backend.liveEntries()[IMPORTED_FROM_WISHLIST])
            assertEquals(LibraryStatus.Completed.apiName, harness.entry(IMPORTED_FROM_WISHLIST)?.status)
            assertEquals(setOf(IMPORTED_FROM_WISHLIST), harness.backend.listItems(LIST_A))
            assertEquals(true, harness.item(LIST_A, IMPORTED_FROM_WISHLIST)?.present)
            assertEquals(emptyList(), harness.pendingRows())
        }

    private suspend fun Harness.collection(): List<ShelfEntry> {
        val games = mutableListOf<ShelfEntry>()
        var cursor: String? = null
        do {
            val page = repository.page(sort = LibrarySort.Added, cursor = cursor).value()
            games += page.items
            cursor = page.nextCursor
        } while (cursor != null)
        return games
    }
}
