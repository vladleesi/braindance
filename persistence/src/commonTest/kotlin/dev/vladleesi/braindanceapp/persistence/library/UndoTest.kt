// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.persistence.parseObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class UndoTest {
    @Test
    fun onlyTheLatestNoticeCanBeUndone() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.readGame(6)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            val first = checkNotNull(harness.repository.notice.value)
            harness.repository.setStatus(6, LibraryStatus.Playing)
            val second = checkNotNull(harness.repository.notice.value)

            harness.repository.undo(first.id)
            harness.settle()

            assertEquals(
                GameStanding.InCollection(LibraryStatus.Playing),
                harness.repository.memory.value.games[5]
                    ?.standing,
            )
            assertEquals(second, harness.repository.notice.value, "an older notice does nothing")

            harness.repository.undo(second.id)
            harness.settle()

            assertEquals(
                GameStanding.NotInLibrary,
                harness.repository.memory.value.games[6]
                    ?.standing,
            )
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Playing),
                harness.repository.memory.value.games[5]
                    ?.standing,
            )
            assertNull(harness.repository.notice.value)
        }

    @Test
    fun anErrorNoticeMakesTheOlderNoticeInert() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            val first = checkNotNull(harness.repository.notice.value)
            harness.repository.deleteList("not-a-list")
            harness.repository.dismiss(first.id + 1)
            harness.backend.limits = harness.backend.limits.copy(games = 0)

            harness.repository.undo(first.id + 5)

            assertEquals(
                GameStanding.InCollection(LibraryStatus.Playing),
                harness.repository.memory.value.games[5]
                    ?.standing,
            )
        }

    @Test
    fun undoingARemovalBringsBackTheStatusAndTheFieldsItDropped() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(
                5,
                "playing",
                mapOf(
                    "notes" to JsonPrimitive("a long note"),
                    "rating" to JsonPrimitive("9"),
                ),
            )
            harness.signInAndSync()
            harness.repository.readGame(5)

            harness.repository.removeFromCollection(5)
            val removal = checkNotNull(harness.repository.notice.value)
            assertEquals(LibraryNoticeContent.RemovedFromCollection, removal.content)
            assertTrue(removal.canUndo)
            // The removal reaches the server first, so the fields are gone there.
            harness.pass(15.seconds)
            assertEquals(emptyMap(), harness.backend.entryFields(5))

            harness.repository.undo(removal.id)
            harness.pass(30.seconds)

            assertEquals(mapOf(5L to "playing"), harness.backend.liveEntries())
            assertEquals(JsonPrimitive("a long note"), harness.backend.entryFields(5)["notes"])
            assertEquals(JsonPrimitive("9"), harness.backend.entryFields(5)["rating"])
            assertEquals(
                GameStanding.InCollection(LibraryStatus.Playing),
                harness.repository.memory.value.games[5]
                    ?.standing,
            )
        }

    @Test
    fun undoingARemovalThatNeverLeftTheDeviceSendsNothing() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(5, "playing", mapOf("notes" to JsonPrimitive("kept")))
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.goOffline()

            harness.repository.removeFromCollection(5)
            harness.settle()
            harness.repository.undo(checkNotNull(harness.repository.notice.value).id)
            harness.pass(3.seconds)

            // The entry is as the server holds it again, so there is nothing to send.
            assertNull(harness.pendingEntry(5))
            assertEquals(
                "kept",
                harness.entry(5)?.fields?.let {
                    parseObject(it)["notes"]?.let { note ->
                        (note as JsonPrimitive).content
                    }
                },
            )
            harness.goOnline()
            harness.pass(LONG_WAIT / 10)
            assertEquals(0, harness.backend.count("POST sync"))
            assertEquals(JsonPrimitive("kept"), harness.backend.entryFields(5)["notes"])
        }

    @Test
    fun deletingAListCannotBeUndone() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.signInAndSync()

            harness.repository.deleteList(LIST_A)

            val notice = checkNotNull(harness.repository.notice.value)
            assertEquals(LibraryNoticeContent.ListDeleted("Mine"), notice.content)
            assertEquals(false, notice.canUndo)
        }

    @Test
    fun takingAGameOffAListCanBeUndone() =
        harnessTest { harness ->
            harness.backend.serverCreateList(LIST_A, "Mine")
            harness.backend.serverAddToList(LIST_A, 5)
            harness.signInAndSync()
            harness.repository.readGame(5)

            harness.repository.setOnList(LIST_A, 5, false)
            val notice = checkNotNull(harness.repository.notice.value)
            assertEquals(LibraryNoticeContent.RemovedFromList("Mine"), notice.content)
            harness.repository.undo(notice.id)
            harness.pass(30.seconds)

            assertEquals(setOf(5L), harness.backend.listItems(LIST_A))
        }
}
