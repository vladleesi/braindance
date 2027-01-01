// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogRead
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Removals and a game's log: what an Undo brings back when the removal is on its way or another device has been at the
 * game, and what the player is told where a removal made elsewhere drops something they wrote.
 */
class LogRemovalsTest {
    /** A value for every field of a log. */
    private val wholeLog =
        mapOf(
            "rating" to text("loved"),
            "hours" to JsonPrimitive(12.0),
            "platform_id" to JsonPrimitive(6),
            "started_on" to text("2026-03-01"),
            "finished_on" to text("2026-03-09"),
            "notes" to text("Old"),
            "owned_copy" to
                buildJsonObject {
                    put("kind", "digital")
                    put("places", buildJsonArray { add(JsonPrimitive("steam")) })
                },
            "edition_id" to JsonPrimitive(900L),
            "all_achievements" to JsonPrimitive(true),
        )

    private suspend fun Harness.removeAndAddAgain(gameId: Long) {
        repository.removeFromCollection(gameId)
        pass(1.minutes)
        repository.setStatus(gameId, LibraryStatus.Playing)
        settle()
    }

    /** The log the phone shows and the one the server holds have nothing in them. */
    private suspend fun Harness.assertEmptyLog(
        gameId: Long,
        message: String? = null,
    ) {
        assertEquals("playing", backend.statusOf(gameId), message)
        assertEquals(emptyMap(), backend.entryFields(gameId), message)
        val log = log(gameId)
        assertEquals(GameLog(log.version, LibraryStatus.Playing), log, message)
        assertEquals(0, pendingRows().size, message)
    }

    @Test
    fun aGameAddedAgainByHandStartsWithAnEmptyLogEverywhere() {
        listOf(false, true).forEach { clearsTheNoteFirst ->
            harnessTest { harness ->
                harness.playingAndOffline(5, wholeLog)
                if (clearsTheNoteFirst) harness.save(5, LibraryEntryChange(notes = JsonNull))

                harness.removeAndAddAgain(5)
                syncNow(harness)

                harness.assertEmptyLog(5, "clears the note first: $clearsTheNoteFirst")
                assertNull(harness.failure())
            }
        }
    }

    @Test
    fun aGameAddedAgainStillStartsEmptyAfterItsStatusIsSetBack() {
        // As it is, and with the game removed once more and that removal undone, all before anything is sent.
        listOf(false, true).forEach { removesAndUndoes ->
            harnessTest { harness ->
                harness.playingAndOffline(5)
                harness.backend.serverSetStatus(5, "playing", mapOf("notes" to text("Web")))
                // Later than the note by the clock, and no time passes again until the sync.
                harness.pass(1.minutes)
                harness.repository.removeFromCollection(5)
                harness.repository.setStatus(5, LibraryStatus.Completed)
                harness.settle()
                if (removesAndUndoes) {
                    harness.repository.removeFromCollection(5)
                    harness.settle()
                    harness.repository.undo(assertNotNull(harness.repository.notice.value).id)
                    harness.settle()
                }
                harness.repository.setStatus(5, LibraryStatus.Playing)
                harness.settle()

                syncNow(harness)

                harness.assertEmptyLog(5, "removed and undone: $removesAndUndoes")
            }
        }
    }

    @Test
    fun refusedDatesDoNotLeaveAGameThatStartsOverWithItsOldLog() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.backend.serverSetStatus(5, "playing", mapOf("notes" to text("Web")))
            harness.pass(1.minutes)
            harness.repository.removeFromCollection(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            val day = text("2026-05-01")
            harness.save(5, LibraryEntryChange(startedOn = day))
            harness.backend.outcome = { change ->
                ("rejected" to "invalid_started_on").takeIf { change.fields?.get("started_on") == day }
            }

            syncNow(harness)

            assertEquals(LibraryFailure.DatesNotSaved, harness.failure())
            harness.assertEmptyLog(5)
        }

    /** The dates another save left on the server, synced to the phone, and then no connection. */
    private suspend fun Harness.datedAndOffline(gameId: Long) =
        playingAndOffline(gameId, mapOf("started_on" to text("2026-03-01"), "finished_on" to text("2026-03-09")))

    private fun Harness.serverDates(gameId: Long) =
        serverField(gameId, "started_on") to serverField(gameId, "finished_on")

    private suspend fun Harness.phoneDates(gameId: Long) = log(gameId).startedOn to log(gameId).finishedOn

    @Test
    fun aRefusedDayDoesNotBringBackTheDatesOfAGameThatStartsOver() {
        val start = "2026-05-01"
        val finish = "2026-05-09"
        // The code, the finish typed beside the start, the day that makes the server refuse, and what stays.
        listOf(
            Refusal("invalid_started_on", null, "started_on", null to null),
            Refusal("invalid_finished_on", finish, "finished_on", start to null),
            Refusal("invalid_dates", finish, "finished_on", null to null),
        ).forEach { (code, typedFinish, refused, left) ->
            harnessTest { harness ->
                harness.datedAndOffline(5)
                harness.repository.removeFromCollection(5)
                harness.repository.setStatus(5, LibraryStatus.Playing)
                harness.settle()
                val finishedOn = typedFinish?.let(::text) ?: JsonNull
                harness.save(5, LibraryEntryChange(startedOn = text(start), finishedOn = finishedOn))
                val day = text(if (refused == "started_on") start else finish)
                harness.backend.outcome = { change ->
                    ("rejected" to code).takeIf { change.fields?.get(refused) == day }
                }

                syncNow(harness)

                assertEquals(left, harness.serverDates(5), code)
                assertEquals(left, harness.phoneDates(5), code)
                assertEquals(LibraryFailure.DatesNotSaved, harness.failure(), code)
                assertEquals(0, harness.pendingRows().size, code)
            }
        }
    }

    private data class Refusal(
        val code: String,
        val typedFinish: String?,
        val refused: String,
        val left: Pair<String?, String?>,
    )

    @Test
    fun aGameThatStartsOverAndIsRefusedForItsDatesTwiceIsNotSentForEver() =
        harnessTest { harness ->
            harness.datedAndOffline(5)
            harness.repository.removeFromCollection(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            harness.save(5, LibraryEntryChange(startedOn = text("2026-05-01"), finishedOn = JsonNull))
            harness.backend.requests.clear()
            // Also the clears are refused, which leaves the server's dates as the only thing to show.
            harness.backend.outcome = { change ->
                ("rejected" to "invalid_started_on").takeIf { "started_on" in change.fields.orEmpty() }
            }

            syncNow(harness)

            assertEquals(3, harness.backend.count("POST sync"), "the day, the clear and then no date at all")
            assertEquals(0, harness.pendingRows().size)
            assertEquals("2026-03-01" to "2026-03-09", harness.phoneDates(5))
        }

    @Test
    fun aDayThePlayerClearedStaysClearedWhenAnotherIsRefused() =
        harnessTest { harness ->
            harness.datedAndOffline(5)
            val day = text("2026-05-01")
            harness.save(5, LibraryEntryChange(startedOn = day, finishedOn = JsonNull))
            harness.backend.outcome = { change ->
                ("rejected" to "invalid_started_on").takeIf { change.fields?.get("started_on") == day }
            }

            syncNow(harness)

            assertEquals("2026-03-01" to null, harness.serverDates(5))
            assertEquals("2026-03-01" to null, harness.phoneDates(5))
            assertEquals(LibraryFailure.DatesNotSaved, harness.failure())
        }

    /**
     * The note "A", a change of the hours that the server puts off, and behind it the status and the note another
     * device then set, which a pull has brought.
     */
    private suspend fun Harness.pulledBehindAWaitingChange(gameId: Long) {
        backend.serverSetStatus(gameId, "playing", mapOf("notes" to text("A")))
        signInAndSync()
        repository.readGame(gameId)
        backend.outcome = { change -> ("deferred" to null).takeIf { change.removed != true } }
        save(gameId, LibraryEntryChange(hours = JsonPrimitive(12.0)))
        pass(1.minutes)
        backend.serverSetStatus(gameId, "paused", mapOf("notes" to text("C")))
        pass(1.minutes)
        repository.refreshNow()
        pass(3.seconds)
        assertEquals("C", log(gameId).notes, "the editor shows it")
    }

    @Test
    fun undoOfARemovalTheServerTookDoesNotSendAnOlderNoteOrStatus() =
        harnessTest { harness ->
            harness.pulledBehindAWaitingChange(5)
            harness.repository.removeFromCollection(5)
            // The removal takes the place of a change that was put off, so a refresh is what sends it now.
            harness.repository.refreshNow()
            harness.pass(3.seconds)
            assertEquals(true, harness.backend.hasTombstone(5))

            harness.repository.undo(assertNotNull(harness.repository.notice.value).id)
            harness.backend.outcome = { null }
            syncNow(harness)

            assertEquals("C", harness.serverField(5, "notes"))
            assertEquals("paused", harness.backend.statusOf(5))
            assertEquals("12.0", harness.serverField(5, "hours"), "the player's own value that waited")
            assertEquals("C", harness.log(5).notes)
        }

    @Test
    fun undoTakesWhatAPullBroughtAfterARemovalThatHasNoAnswer() {
        listOf(text("C"), JsonNull).forEach { later ->
            harnessTest { harness ->
                harness.backend.serverSetStatus(5, "playing", mapOf("notes" to text("A"), "rating" to text("loved")))
                harness.signInAndSync()
                harness.repository.readGame(5)
                // The answer settles nothing, so the removal waits as sent while the pull goes on.
                harness.backend.outcome = { change -> ("from_the_future" to null).takeIf { change.removed == true } }
                harness.repository.removeFromCollection(5)
                harness.pass(1.minutes)
                assertNotNull(assertNotNull(harness.pendingEntry(5)).sentRevision)
                harness.backend.serverSetStatus(5, "paused", mapOf("notes" to later))
                harness.pass(1.minutes)
                harness.repository.refreshNow()
                harness.pass(3.seconds)

                harness.repository.undo(assertNotNull(harness.repository.notice.value).id)
                harness.backend.outcome = { null }
                syncNow(harness)

                val note = later.takeIf { it != JsonNull }?.let { "C" }
                assertEquals(note, harness.serverField(5, "notes"), "$later")
                assertEquals("paused", harness.backend.statusOf(5), "$later")
                assertEquals("loved", harness.serverField(5, "rating"), "$later")
                assertEquals(note.orEmpty(), harness.log(5).notes, "$later")
            }
        }
    }

    @Test
    fun aGameAddedAgainWhileItsRemovalIsUnansweredStartsWithAnEmptyLog() =
        harnessTest { harness ->
            harness.playingAndOffline(5, wholeLog)
            harness.save(5, LibraryEntryChange(notes = JsonNull))
            harness.repository.removeFromCollection(5)
            // Long enough for the removal to be tried: it is marked as sent and no answer comes.
            harness.pass(1.minutes)
            assertNotNull(assertNotNull(harness.pendingEntry(5)).sentRevision)

            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            syncNow(harness)

            harness.assertEmptyLog(5)
        }

    @Test
    fun aNoteThePhoneNeverSawGoesWithTheGameThatIsAddedAgain() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.backend.serverSetStatus(5, "playing", mapOf("notes" to text("Web")))
            harness.pass(1.minutes)

            harness.removeAndAddAgain(5)
            syncNow(harness)

            harness.assertEmptyLog(5)
        }

    @Test
    fun aGameAddedAgainAndThenRemovedElsewhereLosesNothingToBeToldOf() =
        harnessTest { harness ->
            harness.playingAndOffline(5, mapOf("notes" to text("Old")))
            harness.removeAndAddAgain(5)
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)

            syncNow(harness)

            assertEquals(LogRead.Gone, harness.logs.read(5))
            assertNull(harness.failure())
        }

    @Test
    fun undoBringsBackAnUnsentLogOverAnotherDevicesCopyThatAPullHasBrought() =
        harnessTest { harness ->
            harness.signInAndSync()
            // All of it within the delay before a change is sent, so that none of it has left the phone.
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            harness.save(5, LibraryEntryChange(notes = text("Mine"), rating = text("love")))
            harness.pass(10.milliseconds)
            val waiting = assertNotNull(harness.pendingEntry(5))
            assertNull(waiting.sentRevision)
            harness.backend.serverSetStatus(5, "paused", mapOf("rating" to text("like")))
            harness.pass(10.milliseconds)
            harness.repository.removeFromCollection(5)
            harness.settle()
            assertNull(harness.pendingEntry(5), "the server never heard of the game")
            harness.repository.refreshNow()
            harness.pass(3.seconds)
            harness.goOffline()

            harness.repository.undo(assertNotNull(harness.repository.notice.value).id)
            harness.settle()

            assertEquals("Mine", harness.log(5).notes)
            assertEquals(waiting.modifiedAt, assertNotNull(harness.pendingEntry(5)).modifiedAt)
            syncNow(harness)
            assertEquals("Mine", harness.serverField(5, "notes"))
            assertEquals("like", harness.serverField(5, "rating"), "the other device wrote it later")
            assertEquals("paused", harness.backend.statusOf(5))
            assertEquals("like" to "Mine", harness.log(5).rating to harness.log(5).notes)
            assertEquals(0, harness.pendingRows().size)
        }

    /** A removal is on its way, the player takes it back, and another device changes the status before it arrives. */
    private suspend fun Harness.removalThatArrivesAfterUndo(): CompletableDeferred<Unit> {
        backend.serverSetStatus(5, "playing", mapOf("notes" to text("Mine"), "rating" to text("love")))
        signInAndSync()
        repository.readGame(5)
        pass(1.minutes)
        backend.requests.clear()
        val removal = hold("POST sync")
        repository.removeFromCollection(5)
        // Long enough for the removal to leave, and short enough for its request not to time out.
        pass(3.seconds)
        repository.undo(assertNotNull(repository.notice.value).id)
        pass(1.seconds)
        backend.serverSetStatus(5, "paused")
        // Later than that change by the clock, which a change of the same millisecond would not be.
        pass(10.milliseconds)
        return removal
    }

    @Test
    fun aRemovalThatArrivesAfterUndoAndAStatusChangeElsewhereDoesNotTakeTheLog() =
        harnessTest { harness ->
            val removal = harness.removalThatArrivesAfterUndo()

            removal.complete(Unit)
            harness.pass(LONG_WAIT)

            assertNull(harness.failure())
            assertEquals("playing", harness.backend.statusOf(5))
            assertEquals("Mine", harness.serverField(5, "notes"))
            assertEquals("love", harness.serverField(5, "rating"))
            assertEquals("Mine", harness.log(5).notes)
            assertEquals(0, harness.pendingRows().size)
            assertEquals(3, harness.backend.count("POST sync"), "the removal, the restore and the restore once more")
        }

    @Test
    fun aRestoredLogIsSentOnceMoreAndNoOftener() =
        harnessTest { harness ->
            val removal = harness.removalThatArrivesAfterUndo()
            harness.backend.outcome = { change ->
                ("rejected" to "status_required").takeIf { change.removed != true }
            }

            removal.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals(3, harness.backend.count("POST sync"))
            assertEquals(LibraryFailure.ChangeNotSaved, harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aGameRemovedElsewhereAfterUndoStaysRemoved() =
        harnessTest { harness ->
            harness.playingAndOffline(5, mapOf("notes" to text("Old")))
            harness.repository.removeFromCollection(5)
            harness.pass(1.minutes)
            harness.repository.undo(assertNotNull(harness.repository.notice.value).id)
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.pass(1.minutes)
            // The status is older than the removal and the note is newer, so only the note is refused.
            harness.save(5, LibraryEntryChange(notes = text("Mine")))

            syncNow(harness)

            assertEquals(true, harness.backend.hasTombstone(5))
            assertEquals(LogRead.Gone, harness.logs.read(5))
            assertEquals(LibraryFailure.ChangeNotSaved, harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun notesLostToARemovalElsewhereAreSaidSoThoughAStatusBringsTheGameBack() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.pass(1.minutes)
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.settle()

            syncNow(harness)

            assertEquals("completed", harness.backend.statusOf(5))
            assertNull(harness.serverField(5, "notes"))
            assertEquals(LibraryFailure.ChangeNotSaved, harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun notesLostToARemovalElsewhereAreSaidSoAlsoWhenTheGameWasAddedThereAgain() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.backend.serverSetStatus(5, "paused")

            syncNow(harness)

            assertNull(harness.serverField(5, "notes"))
            assertEquals(LibraryFailure.ChangeNotSaved, harness.failure())
        }

    @Test
    fun notesWrittenAgainWhileTheAnswerIsOnItsWayAreNotCalledLost() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("First")))
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.pass(1.minutes)
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.settle()
            val held = sendAndHold(harness)

            harness.save(5, LibraryEntryChange(notes = text("Second")))
            held.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals("Second", harness.serverField(5, "notes"))
            assertNull(harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aNoteWrittenElsewhereAfterTheGameWasAddedAgainWinsWithoutANotice() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.backend.serverSetStatus(5, "paused", mapOf("notes" to text("Again")))

            syncNow(harness)

            assertEquals("Again", harness.serverField(5, "notes"))
            assertNull(harness.failure())
        }

    @Test
    fun aNewerValueFromAnotherDeviceWinsWithoutANotice() {
        listOf(text("Web"), JsonNull).forEach { later ->
            harnessTest { harness ->
                harness.playingAndOffline(5, mapOf("notes" to text("Old")))
                harness.save(5, LibraryEntryChange(notes = text("Mine")))
                harness.pass(1.minutes)
                harness.backend.serverSetStatus(5, "playing", mapOf("notes" to later))
                harness.pass(1.minutes)
                harness.repository.setStatus(5, LibraryStatus.Completed)
                harness.settle()

                syncNow(harness)

                assertNull(harness.failure(), "$later")
                assertEquals("completed", harness.backend.statusOf(5), "$later")
            }
        }
    }
}
