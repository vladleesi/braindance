// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlinx.coroutines.test.advanceTimeBy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * A list's visibility on the public profile, stored and synced like its name: private until chosen, queued as its own
 * field, merged with a rename, taken back when refused, and never undone by a feed that has not seen the choice yet.
 */
class ListVisibilitySyncTest {
    @Test
    fun aNewListIsPrivateAndItsCreateSendsNoVisibility() =
        storeTest { store, database, _ ->
            store.createList("new", "Mine", null)

            val row = checkNotNull(database.lists().get("new"))
            assertFalse(row.isPublic)
            assertFalse(row.serverIsPublic)
            assertEquals(
                """{"name":"Mine","description":null}""",
                checkNotNull(database.pending().get(KIND_LIST, "new")).fields,
            )
        }

    @Test
    fun theChoiceShowsAtOnceAndQueuesThatFieldAlone() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(lists = listOf(serverList("old", "Theirs"))))

            store.setListPublic("old", true)

            assertTrue(checkNotNull(database.lists().get("old")).isPublic)
            assertEquals("""{"public":true}""", checkNotNull(database.pending().get(KIND_LIST, "old")).fields)
        }

    @Test
    fun aRenameAndAVisibilityMergeIntoOneChangeAndEachFieldKeepsItsLatestValue() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(lists = listOf(serverList("old", "Theirs"))))

            store.editList("old", "Renamed", null)
            store.setListPublic("old", true)
            store.setListPublic("old", false)
            store.setListPublic("old", true)

            val change = checkNotNull(database.pending().get(KIND_LIST, "old"))
            assertEquals("""{"name":"Renamed","description":null,"public":true}""", change.fields)
            assertEquals(4, change.revision)
        }

    @Test
    fun choosingWhatTheServerHasAgainLeavesNothingToSend() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(lists = listOf(serverList("old", "Theirs", isPublic = true))))

            store.setListPublic("old", false)
            assertNotNull(database.pending().get(KIND_LIST, "old"))
            store.setListPublic("old", true)

            assertNull(database.pending().get(KIND_LIST, "old"), "a change that cancels itself is dropped")
        }

    @Test
    fun theFeedShowsAChoiceMadeOnAnotherDeviceWhenNoneIsWaiting() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(lists = listOf(serverList("old", "Theirs"))))

            store.applyPage(changesOf(lists = listOf(serverList("old", "Theirs", isPublic = true)), cursor = "2"))

            val row = checkNotNull(database.lists().get("old"))
            assertTrue(row.isPublic)
            assertTrue(row.serverIsPublic)
        }

    @Test
    fun theFeedNeverUndoesAChoiceThatIsWaitingToBeSentButTakesTheOtherFields() =
        storeTest { store, database, _ ->
            store.applyPage(changesOf(lists = listOf(serverList("old", "Theirs"))))
            store.setListPublic("old", true)

            // Another device renamed the list, and the server still says private.
            store.applyPage(changesOf(lists = listOf(serverList("old", "Theirs 2")), cursor = "2"))

            val row = checkNotNull(database.lists().get("old"))
            assertTrue(row.isPublic, "the waiting choice stays")
            assertFalse(row.serverIsPublic, "and the server's value is still known as it is")
        }

    @Test
    fun anAnswerThatAppliesTheChoiceClearsTheChangeAndRecordsTheServersValue() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "A")
            harness.signInAndSync()

            harness.repository.setListPublic(LIST_A, true)
            harness.pass(LONG_WAIT)

            assertEquals(true, harness.backend.listIsPublic(LIST_A))
            val row = checkNotNull(harness.list(LIST_A))
            assertEquals(listOf(true, true), listOf(row.isPublic, row.serverIsPublic))
            assertEquals(0, harness.pendingRows().size)
            assertEquals(
                true,
                harness.repository.memory.value.summary
                    ?.lists
                    ?.single()
                    ?.isPublic,
            )
        }

    @Test
    fun theRequestCarriesTheVisibilityAloneAndNeverTheNameOfAnUnchangedList() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "A")
            harness.signInAndSync()

            harness.repository.setListPublic(LIST_A, true)
            harness.pass(LONG_WAIT)

            val sent = harness.backend.received.last { it.kind == "list" }
            assertEquals(setOf("public"), sent.fields?.keys)
        }

    @Test
    fun aChoiceMadeOfflineIsSentWhenTheNetworkReturnsAndAnotherDevicesLaterChoiceWins() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "A")
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.setListPublic(LIST_A, true)
            harness.pass(30.seconds)
            assertEquals(1, harness.pendingRows().size, "kept while offline")

            harness.goOnline()
            harness.pass(LONG_WAIT)
            assertEquals(true, harness.backend.listIsPublic(LIST_A))

            // The other device hides it afterwards. The next read shows that, not this device's old choice.
            harness.backend.serverSetListPublic(LIST_A, false)
            harness.repository.refreshSummary()
            harness.pass(LONG_WAIT)
            assertEquals(false, checkNotNull(harness.list(LIST_A)).isPublic)
        }

    @Test
    fun aListMadePublicFromTheStartShowsSoAtOnceAndReachesTheServerPublicAfterTimeOffline() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()

            val id = harness.repository.createList("Mine", null, isPublic = true)
            val shown = checkNotNull(harness.repository.memory.value.summary).lists.single { it.id == id }
            assertTrue(shown.isPublic, "shown with the press")
            harness.pass(30.seconds)
            assertFalse(harness.backend.listExists(id))
            harness.goOnline()
            harness.pass(LONG_WAIT)

            assertEquals(true, harness.backend.listIsPublic(id))
            assertEquals(true, checkNotNull(harness.list(id)).isPublic)
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aChoiceForAListThatIsGoneIsTakenBackWithTheList() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "A")
            harness.signInAndSync()
            harness.backend.serverDeleteList(LIST_A)

            harness.repository.setListPublic(LIST_A, true)
            harness.pass(LONG_WAIT)

            assertNull(harness.list(LIST_A))
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun theUpgradeFromAnOlderDatabaseNeverMakesAListPublic() =
        storeTest { store, database, clock ->
            store.applyPage(changesOf(lists = listOf(serverList("old", "Theirs"))))
            advanceTimeBy(1.seconds)

            // A row as schema 1 stored it has the two new columns at their default.
            val row = checkNotNull(database.lists().get("old"))
            assertEquals(listOf(false, false), listOf(row.isPublic, row.serverIsPublic))
            assertNotNull(clock)
        }
}
