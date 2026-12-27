// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.ListItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TombstoneTest {
    @Test
    fun aDeletedListTakesItsGamesAndItsWaitingChangesWithIt() =
        storeTest { store, database, _ ->
            store.applyPage(
                changesOf(
                    lists = listOf(serverList("a", "First")),
                    items = listOf(ListItem("a", 1, "2026-12-01T10:00:00Z", removed = false)),
                ),
            )
            store.editList("a", "Mine", null)
            store.setOnList("a", 2, true)

            val effects =
                store.applyPage(
                    changesOf(lists = listOf(serverList("a", null, deleted = true)), cursor = "2"),
                )

            assertNull(database.lists().get("a"))
            assertNull(database.listItems().get("a", 1))
            assertNull(database.listItems().get("a", 2))
            assertEquals(0, database.pending().count())
            assertTrue(effects.listGone, "work was waiting for the list, so the player is told")
        }

    @Test
    fun aDeletedListWithNothingWaitingIsQuiet() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(lists = listOf(serverList("a", "First"))))

            val effects =
                store.applyPage(
                    changesOf(lists = listOf(serverList("a", null, deleted = true)), cursor = "2"),
                )

            assertNull(database.lists().get("a"))
            assertEquals(false, effects.listGone)
        }

    @Test
    fun theListsOwnDeleteIsNotAGoneNotice() =
        storeTest { store, _, _ ->
            store.applyPage(changesOf(lists = listOf(serverList("a", "First"))))
            store.deleteList("a")

            val effects =
                store.applyPage(
                    changesOf(lists = listOf(serverList("a", null, deleted = true)), cursor = "2"),
                )

            assertEquals(false, effects.listGone)
        }

    @Test
    fun aListDeletedElsewhereWhileTheGameTickWaitsEndsWithAGoneNotice() =
        harnessTest { harness ->
            harness.backend.serverCreateList("aaaaaaaa-0000-4000-8000-000000000001", "Mine")
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.readGame(9)
            harness.repository.setOnList("aaaaaaaa-0000-4000-8000-000000000001", 9, true)
            harness.pass(LONG_WAIT / 20)
            harness.backend.serverDeleteList("aaaaaaaa-0000-4000-8000-000000000001")

            harness.goOnline()
            harness.pass(LONG_WAIT / 4)

            assertNull(harness.list("aaaaaaaa-0000-4000-8000-000000000001"))
            assertEquals(0, harness.pendingRows().size)
            assertEquals(
                LibraryNoticeContent.Failed(LibraryFailure.ListGone),
                harness.repository.notice.value
                    ?.content,
            )
        }
}
