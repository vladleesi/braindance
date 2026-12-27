// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.ListItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * A change says `known` when the server has already delivered or answered with what it changes, so that a server that
 * pruned the deletion can tell an old edit of a deleted game from a game added offline long ago. Nothing else counts:
 * not a send mark, which stays after a request that failed to reach the server, and not a local row.
 */
class KnownFlagTest {
    private fun SentBatch.knownKeys(): Set<String> = filter(::isKnown).map { it.entityKey }.toSet()

    @Test
    fun aGameThatWasNeverOnTheServerIsACreate() =
        storeTest { store, _, _ ->
            store.setStatus(1, "backlog", null)

            val batch = store.nextBatch(10) { _, _ -> true }

            assertEquals(setOf("1"), batch.map { it.entityKey }.toSet())
            assertEquals(emptySet(), batch.knownKeys())
        }

    @Test
    fun aGameTheServerDeliveredIsKnownWhenItIsChanged() =
        storeTest { store, _, _ ->
            store.applyPage(changesOf(entries = listOf(entryOf(1, "playing"))))
            store.setStatus(1, "completed", null)

            assertEquals(setOf("1"), store.nextBatch(10) { _, _ -> true }.knownKeys())
        }

    @Test
    fun aGameTheServerRemovedStaysKnownWhileAChangeWaits() =
        storeTest { store, _, _ ->
            store.applyPage(changesOf(entries = listOf(entryOf(1, "playing"))))
            store.setStatus(1, "completed", null)
            // The feed delivers the removal while the change waits.
            store.applyPage(changesOf(entries = listOf(entryOf(1, null, removed = true, version = 2)), cursor = "2"))

            assertEquals(setOf("1"), store.nextBatch(10) { _, _ -> true }.knownKeys())
        }

    @Test
    fun aSendMarkAloneNeverMakesAGameKnown() =
        storeTest { store, _, _ ->
            store.setStatus(1, "backlog", null)
            store.nextBatch(10) { _, _ -> true }
            // The request never reached the server, so the mark stays: the next batch must still call it a create.
            val again = store.nextBatch(10) { _, _ -> true }
            assertEquals(emptySet(), again.knownKeys())
        }

    @Test
    fun aListAndItsGamesAreKnownOnlyOnceTheServerHasDeliveredThem() =
        storeTest { store, _, _ ->
            store.createList("new", "Mine", null)
            store.applyPage(changesOf(lists = listOf(serverList("old", "Theirs"))))
            store.editList("old", "Renamed", null)

            val batch = store.nextBatch(10) { _, _ -> true }

            assertEquals(setOf("old"), batch.knownKeys())
            assertEquals(setOf("new", "old"), batch.map { it.entityKey }.toSet())
        }

    @Test
    fun aGameOnAListIsKnownOnceTheServerDeliveredItEvenAsARemoval() =
        storeTest { store, _, _ ->
            store.applyPage(
                changesOf(
                    lists = listOf(serverList("a", "L")),
                    items = listOf(ListItem("a", 1, "2026-12-01T10:00:00Z", removed = false)),
                ),
            )
            // Game 2 is put on the list here, and the server's feed then delivers it as removed: it had it once.
            store.setOnList("a", 2, true)
            store.setOnList("a", 1, false)
            store.applyPage(
                changesOf(items = listOf(ListItem("a", 2, "2026-12-01T10:00:00Z", removed = true)), cursor = "2"),
            )

            val batch = store.nextBatch(10) { _, _ -> true }

            assertEquals(setOf("a/1", "a/2"), batch.knownKeys())
        }

    @Test
    fun aGameOnAListTheServerNeverMentionedIsACreate() =
        storeTest { store, _, _ ->
            store.applyPage(changesOf(lists = listOf(serverList("a", "L"))))
            store.setOnList("a", 3, true)

            val batch = store.nextBatch(10) { _, _ -> true }

            assertEquals(setOf("a/3"), batch.map { it.entityKey }.toSet())
            assertEquals(emptySet(), batch.knownKeys())
        }

    @Test
    fun theRequestCarriesKnownAsTrueOrLeavesItOutAndNeverSendsFalse() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(10, "playing")
            harness.backend.game(11, "New game")
            harness.signInAndSync()
            harness.repository.readGame(10)
            harness.repository.readGame(11)
            harness.pass(1.seconds)
            harness.goOffline()
            harness.repository.setStatus(10, LibraryStatus.Completed)
            harness.repository.setStatus(11, LibraryStatus.Playing)
            harness.pass(5.seconds)
            harness.goOnline()
            harness.pass(LONG_WAIT / 4)

            val sent = harness.backend.received.associateBy { it.igdbGameId }
            assertEquals(true, sent.getValue(10).known)
            assertEquals(null, sent.getValue(11).known)
            val text = harness.backend.bodies.joinToString()
            assertTrue("\"known\":true" in text)
            assertFalse("\"known\":false" in text, "false is never sent")
            assertFalse("\"known\":null" in text, "null is never sent")
            assertEquals(2, harness.backend.liveEntries().size)
        }

    @Test
    fun aGameTheServerAnsweredForIsKnownOnTheNextChange() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "L")
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.pass(1.seconds)
            harness.repository.setOnList(LIST_A, 5, true)
            harness.pass(LONG_WAIT / 20)
            assertEquals(setOf(5L), harness.backend.listItems(LIST_A))
            assertTrue(harness.backend.received.all { it.known == null }, "the first add was a create")

            harness.goOffline()
            harness.repository.setOnList(LIST_A, 5, false)
            harness.pass(5.seconds)
            harness.goOnline()
            harness.pass(LONG_WAIT / 20)

            val removal = harness.backend.received.last { it.listId == LIST_A }
            assertEquals(true, removal.removed)
            assertEquals(true, removal.known, "the answer to the add carried the game, so the server had it")
        }
}
