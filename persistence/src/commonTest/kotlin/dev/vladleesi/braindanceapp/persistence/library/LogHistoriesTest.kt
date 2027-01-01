// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogRead
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val HISTORIES = 60
private const val STEPS = 9
private const val PAUSE_SECONDS = 8

/** Long enough for a removal to leave the phone, and short enough for its request not to time out. */
private val IN_FLIGHT = 3.seconds

/** Later by the clock, which a change of the same millisecond would not be. */
private val A_MOMENT = 10.milliseconds

/** Every field a history changes. The two dates are changed together, so they count as one. */
private val FIELDS = listOf("status", "notes", "rating", "hours", "owned_copy", "dates")

/** The dates of a log that has none. */
private const val NO_DATES = "null..null"

/**
 * Many histories of one game's log, from fixed seeds, against a simple model of what must be left in the end: every
 * field holds what was written to it last, whichever device wrote it and whenever the phone's change reached the
 * server. One phone removes and undoes too, and a second device writes too. Where the second device removes the game,
 * what that takes depends on when the phone's change arrived, so the model asks less: phone and server agree, and
 * nothing the phone wrote and the server never held goes without a notice.
 */
class LogHistoriesTest {
    @Test
    fun onePhoneEndsWithWhatThePlayerSawLast() =
        harnessTest { harness ->
            val wrong = mutableListOf<String>()
            repeat(HISTORIES) { seed ->
                val history = History(harness, 1000L + seed, Random(seed), seed == 0)
                history.begin()
                var removed = false
                repeat(STEPS) { step ->
                    // A removed game takes no more changes: adding it again by hand is another story.
                    // Few removals stay: what a removed game held can no longer be compared.
                    when (val move = history.random.nextInt(if (removed) 4 else 20)) {
                        0, 1, 2, 3 -> history.connection(move)
                        4, 5, 6, 7, 8, 9, 10 -> history.save(step, mayClearTheFinish = true)
                        11, 12 -> history.changeStatus()
                        13, 14, 15, 16, 17, 18 -> history.removeAndUndo(atOnce = history.random.nextBoolean())
                        else -> {
                            history.remove()
                            removed = true
                        }
                    }
                    history.wait()
                }
                history.syncEverything()
                val end = history.phone()
                val server = history.server()
                val expected = history.latest.toMap().takeUnless { removed }
                if (server != expected || end != expected || harness.pendingRows().isNotEmpty()) {
                    wrong += "seed $seed ${history.trace}\n latest=$expected\n server=$server\n phone=$end"
                }
            }
            assertEquals(emptyList(), wrong)
        }

    @Test
    fun withASecondDeviceTheLaterChangeOfEachFieldWins() =
        harnessTest { harness ->
            val wrong = mutableListOf<String>()
            var lateRemovals = 0
            repeat(HISTORIES) { seed ->
                val history = History(harness, 2000L + seed, Random(seed), seed == 0)
                history.begin()
                repeat(STEPS) { step ->
                    when (val move = history.random.nextInt(12)) {
                        0, 1, 2, 3 -> history.connection(move)
                        // Two devices set both dates, so that they stay one field to the model.
                        4, 5 -> history.save(step, mayClearTheFinish = false)
                        6 -> history.changeStatus()
                        // Taken back before it could be sent, a removal changes nothing.
                        7 -> history.removeAndUndo(atOnce = true)
                        // Nor does one that arrives after Undo and after a change elsewhere.
                        8 -> if (history.undoBeforeTheRemovalArrives()) lateRemovals += 1
                        else -> history.writeElsewhere(step)
                    }
                    history.wait()
                }
                history.syncEverything()
                val end = history.phone()
                val server = history.server()
                val expected = history.latest.toMap()
                if (server != expected || end != expected || harness.pendingRows().isNotEmpty()) {
                    wrong += "seed $seed ${history.trace}\n latest=$expected\n server=$server\n phone=$end"
                }
            }
            assertEquals(emptyList(), wrong)
            assertTrue(lateRemovals > 0, "no history reached a removal that arrives late")
        }

    @Test
    fun withRemovalsOnBothDevicesNothingIsLostWithoutANotice() =
        harnessTest { harness ->
            val wrong = mutableListOf<String>()
            var removedWhileUnsent = 0
            var addedBesideAnUnsentLog = 0
            repeat(HISTORIES) { seed ->
                val history = History(harness, 3000L + seed, Random(seed), seed == 0)
                history.begin()
                repeat(STEPS) { step ->
                    when (val move = history.random.nextInt(14)) {
                        0, 1, 2, 3 -> history.connection(move)
                        4, 5 -> history.save(step, mayClearTheFinish = false)
                        6 -> history.changeStatus()
                        7 -> history.removeAndUndo(atOnce = history.random.nextBoolean())
                        8 -> history.writeElsewhere(step)
                        9, 10 -> if (history.removeElsewhere()) removedWhileUnsent += 1
                        11 -> history.addElsewhere()
                        else -> if (history.undoOverACopyAddedElsewhere(step)) addedBesideAnUnsentLog += 1
                    }
                    history.wait()
                    history.look()
                }
                history.syncEverything()
                history.look()
                val end = history.phone()
                val server = history.server()
                val missing = history.missingOnTheServer()
                val isSilent = missing.isNotEmpty() && !history.isTold
                if (server != end || isSilent || harness.pendingRows().isNotEmpty()) {
                    wrong += "seed $seed ${history.trace}\n missing=$missing\n server=$server\n phone=$end"
                }
            }
            assertEquals(emptyList(), wrong)
            assertTrue(removedWhileUnsent > 0, "no history removed a game elsewhere while a change waited")
            assertTrue(addedBesideAnUnsentLog > 0, "no history undid beside a copy another device added")
        }

    private class History(
        private val harness: Harness,
        private val gameId: Long,
        val random: Random,
        /** The first history of a test signs in, and the others follow on the same device. */
        private val signsIn: Boolean,
    ) {
        val trace = mutableListOf<String>()

        /** What was written last to each field, by either device, as [phone] and [server] show a log. */
        val latest = mutableMapOf<String, String?>()

        /** What the phone wrote to each field, while neither device has written the field since. */
        private val mine = mutableMapOf<String, String>()

        /** What the phone wrote that the server did not hold when the other device removed the game. */
        private val unsent = mutableMapOf<String, String>()

        /** Whether the player has been told that something was not saved. */
        var isTold = false
            private set

        private val logs get() = OfflineGameLogs(harness.repository)

        suspend fun begin() {
            online()
            harness.backend.serverSetStatus(
                gameId,
                "playing",
                mapOf(
                    "notes" to JsonPrimitive("first"),
                    "rating" to JsonPrimitive("love"),
                    "hours" to JsonPrimitive(1.0),
                    "owned_copy" to copyOf("digital"),
                    "started_on" to JsonPrimitive("2026-01-01"),
                    "finished_on" to JsonPrimitive("2026-03-01"),
                ),
            )
            if (signsIn) harness.signInAndSync()
            harness.pass(LONG_WAIT)
            harness.repository.refreshNow()
            harness.repository.readGame(gameId)
            phone()?.let { latest.putAll(it) }
        }

        fun connection(move: Int) {
            when (move) {
                0 -> {
                    trace += "offline"
                    harness.goOffline()
                }
                1 -> {
                    trace += "online"
                    online()
                }
                2 -> {
                    trace += "answer lost"
                    harness.backend.script = { route, _ -> Scripted.LostAfterApply.takeIf { route == "POST sync" } }
                }
                else ->
                    if (random.nextBoolean()) {
                        trace += "restart"
                        harness.stop()
                        harness.start()
                        harness.settle()
                        harness.pass(1.seconds)
                    } else {
                        val isOlder = random.nextBoolean()
                        trace += "older server: $isOlder"
                        harness.backend.refuseBatch = { batch ->
                            Scripted
                                .Status(400, "unknown_field")
                                .takeIf { isOlder && batch.any { "owned_copy" in it.fields.orEmpty() } }
                        }
                    }
            }
        }

        /**
         * Often almost no time, so that the next move meets a change that is not sent yet. Never none: two writes at
         * one millisecond are a tie, which the first of them wins.
         */
        fun wait() {
            val almostNone = random.nextBoolean()
            harness.pass(if (almostNone) 1.milliseconds else random.nextInt(1, PAUSE_SECONDS).seconds)
        }

        suspend fun save(
            step: Int,
            mayClearTheFinish: Boolean,
        ) {
            val shown = phone() ?: return
            val chosen = List(random.nextInt(1, 3)) { FIELDS.drop(1).random(random) }.distinct()
            val changed = mutableMapOf<String, JsonElement>()
            chosen.forEach { field ->
                val clears = field != "dates" && shown[field] != null && random.nextInt(3) == 0
                val value = if (clears) JsonNull else newValue(field, step, shown[field])
                if (field == "dates") {
                    val finish = end(step).takeUnless { mayClearTheFinish && random.nextBoolean() }
                    changed["started_on"] = JsonPrimitive(start(step))
                    changed["finished_on"] = finish?.let(::JsonPrimitive) ?: JsonNull
                    latest[field] = "${start(step)}..$finish"
                } else {
                    changed[field] = value
                    latest[field] = shownAs(field, value)
                }
                unsent.remove(field)
                val written = latest[field]?.takeUnless { it == NO_DATES }
                if (written == null) mine.remove(field) else mine[field] = written
                trace += "phone $field=${latest[field]}"
            }
            // Built by hand: decoding would read an explicit null as a field left alone.
            val change =
                LibraryEntryChange(
                    notes = changed["notes"],
                    rating = changed["rating"],
                    hours = changed["hours"],
                    ownedCopy = changed["owned_copy"],
                    startedOn = changed["started_on"],
                    finishedOn = changed["finished_on"],
                )
            phoneWrites { logs.save(gameId, change, version = 0) }
        }

        suspend fun changeStatus() {
            val shown = phone()?.get("status") ?: return
            val next = listOf(LibraryStatus.Completed, LibraryStatus.Paused, LibraryStatus.Playing)
            val status = next.filter { it.apiName != shown }.random(random)
            latest["status"] = status.apiName
            trace += "phone status=${status.apiName}"
            phoneWrites { harness.repository.setStatus(gameId, status) }
        }

        /**
         * Runs a write of the phone's. A change that leaves the entry as the phone last had it from the server, with
         * nothing sent, is dropped: then what the server holds stands, even where another device wrote it since.
         */
        private suspend fun phoneWrites(write: suspend () -> Unit) {
            val sent = harness.backend.received.size
            write()
            harness.settle()
            val isDropped = harness.pendingEntry(gameId) == null && harness.backend.received.size == sent
            if (isDropped) server()?.let { latest.putAll(it) }
        }

        /** Another device writes one field, and with it the status the server holds. */
        fun writeElsewhere(step: Int) {
            val held = harness.backend.entryFields(gameId)
            val status = harness.backend.statusOf(gameId) ?: return
            val field = FIELDS.drop(1).random(random)
            val clears = field != "dates" && field in held && random.nextInt(3) == 0
            val value =
                if (clears) {
                    JsonNull
                } else {
                    newValue(
                        field,
                        step + STEPS,
                        (held[field] as? JsonPrimitive)?.content,
                    )
                }
            val fields =
                if (field == "dates") {
                    mapOf(
                        "started_on" to JsonPrimitive(start(step + STEPS)),
                        "finished_on" to JsonPrimitive(end(step + STEPS)),
                    )
                } else {
                    mapOf(field to value)
                }
            val before = server()
            harness.backend.serverSetStatus(gameId, status, fields)
            trace += "elsewhere $field=${fields.values.joinToString()}"
            // A change that alters nothing is no change to the server, which keeps the old times.
            if (server() == before) return
            latest["status"] = status
            latest[field] =
                if (field == "dates") "${start(step + STEPS)}..${end(step + STEPS)}" else shownAs(field, value)
            mine.remove(field)
            unsent.remove(field)
        }

        /** Another device removes the game. True when the phone had written something that had not arrived. */
        fun removeElsewhere(): Boolean {
            val held = server() ?: return false
            val waiting = mine.filter { (field, value) -> held[field] != value }
            unsent.putAll(waiting)
            mine.clear()
            latest.clear()
            harness.backend.serverRemove(gameId)
            trace += "elsewhere removes"
            return waiting.isNotEmpty()
        }

        /** Another device adds the game again, once it is gone there. */
        fun addElsewhere() {
            if (server() != null) return
            harness.backend.serverSetStatus(gameId, "paused")
            latest.clear()
            latest["status"] = "paused"
            trace += "elsewhere adds"
        }

        /**
         * A removal is on its way, the player takes it back, and another device changes the status before it arrives.
         * What the player had stays. False when the game is not there to remove.
         */
        suspend fun undoBeforeTheRemovalArrives(): Boolean {
            syncEverything()
            val shown = phone() ?: return false
            val posts = harness.backend.count("POST sync")
            val removal = harness.hold("POST sync", posts + 1)
            harness.repository.removeFromCollection(gameId)
            harness.pass(IN_FLIGHT)
            check(harness.backend.count("POST sync") > posts) { "the removal did not leave" }
            harness.repository.undo(checkNotNull(harness.repository.notice.value).id)
            harness.pass(A_MOMENT)
            val other = if (shown["status"] == "paused") "completed" else "paused"
            harness.backend.serverSetStatus(gameId, other)
            harness.pass(A_MOMENT)
            removal.complete(Unit)
            harness.pass(LONG_WAIT)
            trace += "remove, undo, elsewhere status=$other, removal arrives"
            return true
        }

        /**
         * The phone adds a game the server does not hold and writes a note, another device adds it too, and the phone
         * removes it, hears of the copy and takes the removal back. False when the server or the phone has the game.
         */
        suspend fun undoOverACopyAddedElsewhere(step: Int): Boolean {
            syncEverything()
            if (server() != null || phone() != null) return false
            harness.repository.setStatus(gameId, LibraryStatus.Playing)
            harness.settle()
            val note = "beside $step $gameId"
            logs.save(gameId, LibraryEntryChange(notes = JsonPrimitive(note)), version = 0)
            harness.pass(A_MOMENT)
            harness.backend.serverSetStatus(gameId, "paused")
            harness.pass(A_MOMENT)
            harness.repository.removeFromCollection(gameId)
            harness.settle()
            harness.repository.refreshNow()
            harness.pass(IN_FLIGHT)
            val notice = harness.repository.notice.value
            if (notice?.canUndo != true) return false
            harness.repository.undo(notice.id)
            harness.settle()
            latest.clear()
            latest["status"] = "paused"
            latest["notes"] = note
            unsent.clear()
            mine.clear()
            mine["notes"] = note
            trace += "add, note, elsewhere adds, remove, pull, undo"
            return true
        }

        fun look() {
            if (harness.failure() != null) isTold = true
        }

        /** What the phone wrote and nobody wrote after that, where the server holds something else. */
        fun missingOnTheServer(): Map<String, String> {
            val held = server().orEmpty()
            return (unsent + mine).filter { (field, value) -> held[field] != value }
        }

        suspend fun remove() {
            if (phone() == null) return
            trace += "remove"
            harness.repository.removeFromCollection(gameId)
            harness.settle()
        }

        suspend fun removeAndUndo(atOnce: Boolean) {
            if (phone() == null) return
            trace += "remove, undo"
            harness.repository.removeFromCollection(gameId)
            if (atOnce) harness.settle() else harness.pass(PAUSE_SECONDS.seconds)
            look()
            val notice = harness.repository.notice.value
            if (notice?.canUndo == true) {
                harness.repository.undo(notice.id)
            } else {
                // A notice of something not saved took the place of the one with Undo, so the removal stands.
                latest.clear()
                mine.clear()
                unsent.clear()
            }
            harness.settle()
        }

        suspend fun syncEverything() {
            online()
            harness.backend.refuseBatch = { null }
            harness.pass(LONG_WAIT)
            harness.repository.refreshNow()
            harness.pass(LONG_WAIT)
        }

        /** The log the phone shows, or null when the game is not in the collection. */
        suspend fun phone(): Map<String, String?>? = (logs.read(gameId) as? LogRead.Found)?.log?.shown()

        /** What the server holds, shown as [phone] shows a log, and null as it does for a game that is gone. */
        fun server(): Map<String, String?>? {
            val status = harness.backend.statusOf(gameId)
            if (harness.backend.hasTombstone(gameId) || status == null) return null
            val held = harness.backend.entryFields(gameId)

            fun text(name: String) = (held[name] as? JsonPrimitive)?.content
            return mapOf(
                "status" to status,
                "notes" to text("notes"),
                "rating" to text("rating"),
                "hours" to text("hours")?.toDouble()?.toString(),
                "owned_copy" to (held["owned_copy"] as? JsonObject)?.let { (it["kind"] as JsonPrimitive).content },
                "dates" to "${text("started_on")}..${text("finished_on")}",
            )
        }

        private fun GameLog.shown(): Map<String, String?> =
            mapOf(
                "status" to status?.apiName,
                "notes" to notes.ifEmpty { null },
                "rating" to rating,
                "hours" to hours?.toString(),
                "owned_copy" to copy?.kind,
                "dates" to "$startedOn..$finishedOn",
            )

        private fun online() {
            harness.goOnline()
        }

        private fun newValue(
            field: String,
            step: Int,
            shown: String?,
        ): JsonElement =
            when (field) {
                "notes" -> JsonPrimitive("note $step $gameId")
                "rating" -> JsonPrimitive(if (shown == "love") "like" else "love")
                "hours" -> JsonPrimitive(step + 2.0)
                "owned_copy" -> copyOf(if (shown == "digital") "physical" else "digital")
                else -> JsonNull
            }

        private fun shownAs(
            field: String,
            value: JsonElement,
        ): String? =
            when {
                value is JsonNull -> null
                field == "owned_copy" -> ((value as JsonObject)["kind"] as JsonPrimitive).content
                else -> (value as JsonPrimitive).content
            }

        private fun start(step: Int) = "2026-01-" + (step + 2).toString().padStart(2, '0')

        private fun end(step: Int) = "2026-03-" + (step + 2).toString().padStart(2, '0')

        private fun copyOf(kind: String) =
            buildJsonObject {
                put("kind", kind)
                put("places", buildJsonArray { })
            }
    }
}
