// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.data.library.LogRead
import dev.vladleesi.braindanceapp.data.library.LogSave
import dev.vladleesi.braindanceapp.data.library.LogSummary
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.persistence.parseObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A game's log on the phone: saved on the device first, merged field by field by the server, and never lost. */
class OfflineGameLogsTest {
    private val webFields =
        mapOf(
            "owned_copy" to
                buildJsonObject {
                    put("kind", "digital")
                    put("places", buildJsonArray { add(JsonPrimitive("steam")) })
                },
            "edition_id" to JsonPrimitive(900L),
            "all_achievements" to JsonPrimitive(true),
        )

    @Test
    fun aSavedLogIsOnTheDeviceAtOnceAndOnlyWhatWasChangedGoesToTheServer() =
        harnessTest { harness ->
            harness.playingAndOffline(5, mapOf("hours" to JsonPrimitive(12.0), "notes" to text("Old")))

            val saved = harness.save(5, LibraryEntryChange(notes = text("Mine"), rating = text("loved")))

            assertEquals(LogSave.Saved, saved)
            val log = harness.log(5)
            assertEquals(listOf("Mine", "loved", "12.0"), listOf(log.notes, log.rating, log.hours.toString()))
            assertEquals(
                LogSummary("loved", 12.0, null),
                harness.repository.memory.value.games[5]
                    ?.log,
            )
            assertEquals("""{"rating":"loved","notes":"Mine"}""", assertNotNull(harness.pendingEntry(5)).fields)

            syncNow(harness)
            assertEquals("Mine", harness.serverField(5, "notes"))
            assertEquals("loved", harness.serverField(5, "rating"))
            assertEquals("12.0", harness.serverField(5, "hours"), "a field not touched is not sent")
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aClearedFieldIsClearedOnTheServerToo() =
        harnessTest { harness ->
            harness.playingAndOffline(5, mapOf("hours" to JsonPrimitive(12.0), "notes" to text("Old")))
            harness.save(5, LibraryEntryChange(hours = JsonNull))

            assertNull(harness.log(5).hours)
            syncNow(harness)
            assertNull(harness.serverField(5, "hours"))
            assertEquals("Old", harness.serverField(5, "notes"))
        }

    @Test
    fun aSaveWhileTheDeviceHoldsNoCopyOfAFieldNeverClearsItOnTheServer() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            // The web saves the three after the phone's last sync, so the phone's copy has none of them.
            harness.backend.serverSetStatus(5, "playing", webFields)
            assertNull(harness.log(5).copy)
            harness.pass(3.seconds)

            harness.save(5, LibraryEntryChange(rating = text("liked")))
            syncNow(harness)

            assertEquals(
                """{"kind":"digital","places":["steam"]}""",
                harness.backend.entryFields(5)["owned_copy"].toString(),
            )
            assertEquals("900", harness.serverField(5, "edition_id"))
            assertEquals("true", harness.serverField(5, "all_achievements"))
            assertEquals("liked", harness.serverField(5, "rating"))
            val log = harness.log(5)
            assertEquals(OwnedCopy("digital", listOf("steam")), log.copy, "and the phone has them now")
            assertEquals(900L, log.editionId)
        }

    @Test
    fun whatTheWebSavedShowsOnThePhoneAndUndoOfARemovalBringsItBack() =
        harnessTest { harness ->
            val fields =
                webFields +
                    mapOf(
                        "started_on" to text("2026-03-01"),
                        "finished_on" to text("2026-03-09"),
                        "notes" to text("Web"),
                    )
            harness.playingAndOffline(5, fields)
            val before = harness.log(5)
            assertEquals(OwnedCopy("digital", listOf("steam")), before.copy)
            assertEquals(true, before.allAchievements)
            assertEquals("2026-03-09", before.finishedOn)

            harness.repository.removeFromCollection(5)
            harness.settle()
            assertEquals(LogRead.Gone, harness.logs.read(5))
            assertNull(
                harness.repository.memory.value.games[5]
                    ?.log,
                "a game off the shelf has no log line",
            )
            harness.repository.undo(assertNotNull(harness.repository.notice.value).id)
            harness.settle()

            assertEquals(before, harness.log(5))
            syncNow(harness)
            assertEquals("true", harness.serverField(5, "all_achievements"))
            assertEquals("Web", harness.serverField(5, "notes"))
        }

    @Test
    fun aSavedLogEndsTheUndoThatWaitsForTheSameGame() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            val added = assertNotNull(harness.repository.notice.value)

            harness.save(5, LibraryEntryChange(notes = text("Mine")))

            assertNull(harness.repository.notice.value)
            harness.repository.undo(added.id)
            harness.settle()
            assertEquals("Mine", harness.log(5).notes)
            syncNow(harness)
            assertEquals("Mine", harness.serverField(5, "notes"))
        }

    @Test
    fun aSavedLogLeavesTheUndoOfAnotherGame() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.repository.setStatus(6, LibraryStatus.Playing)
            harness.settle()
            val added = assertNotNull(harness.repository.notice.value)

            harness.save(5, LibraryEntryChange(notes = text("Mine")))

            assertEquals(added, harness.repository.notice.value)
            harness.repository.undo(added.id)
            harness.settle()
            assertEquals(LogRead.Gone, harness.logs.read(6))
            assertEquals("Mine", harness.log(5).notes)
        }

    @Test
    fun aRefusedPairOfDatesGoesBackAndTheNotesAndTheVerdictAreStillSent() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(
                5,
                LibraryEntryChange(
                    startedOn = text("2026-12-20"),
                    finishedOn = text("2026-12-25"),
                    notes = text("Mine"),
                    rating = text("loved"),
                ),
            )
            harness.pass(3.seconds)
            // Another device sets only the finish, later: the phone's start applies over it, and the pair does not fit.
            harness.backend.serverSetStatus(5, "playing", mapOf("finished_on" to text("2026-12-01")))

            syncNow(harness)

            assertEquals("Mine", harness.serverField(5, "notes"))
            assertEquals("loved", harness.serverField(5, "rating"))
            assertNull(harness.serverField(5, "started_on"))
            assertEquals("2026-12-01", harness.serverField(5, "finished_on"))
            val log = harness.log(5)
            assertEquals(listOf(null, "2026-12-01", "Mine"), listOf(log.startedOn, log.finishedOn, log.notes))
            assertEquals(0, harness.pendingRows().size)
            assertEquals(LibraryFailure.DatesNotSaved, harness.failure())
        }

    @Test
    fun aRefusedChangeOfDatesAloneIsDroppedWithTheNotice() =
        harnessTest { harness ->
            harness.playingAndOffline(5, mapOf("notes" to text("Kept")))
            harness.save(5, LibraryEntryChange(startedOn = text("2026-12-20"), finishedOn = text("2026-12-25")))
            harness.pass(3.seconds)
            harness.backend.serverSetStatus(5, "playing", mapOf("finished_on" to text("2026-12-01")))

            syncNow(harness)

            val log = harness.log(5)
            assertEquals(listOf(null, "2026-12-01", "Kept"), listOf(log.startedOn, log.finishedOn, log.notes))
            assertEquals(0, harness.pendingRows().size)
            assertEquals(LibraryFailure.DatesNotSaved, harness.failure())
        }

    @Test
    fun twoDevicesThatChangeTheDatesOfflineEndWithOnePair() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(startedOn = text("2026-12-10"), finishedOn = text("2026-12-12")))
            harness.pass(3.seconds)
            val later = mapOf("started_on" to text("2026-12-15"), "finished_on" to text("2026-12-20"))
            harness.backend.serverSetStatus(5, "playing", later)

            syncNow(harness)

            assertEquals("2026-12-15", harness.serverField(5, "started_on"))
            assertEquals("2026-12-20", harness.serverField(5, "finished_on"))
            val log = harness.log(5)
            assertEquals("2026-12-15" to "2026-12-20", log.startedOn to log.finishedOn)

            harness.goOffline()
            harness.pass(3.seconds)
            harness.backend.serverSetStatus(5, "playing", later)
            harness.pass(3.seconds)
            harness.save(5, LibraryEntryChange(startedOn = text("2026-11-01"), finishedOn = JsonNull))
            syncNow(harness)

            assertEquals("2026-11-01", harness.serverField(5, "started_on"), "the phone's pair is the later one now")
            assertNull(harness.serverField(5, "finished_on"))
        }

    @Test
    fun notesWrittenAfterAnotherDeviceRemovedTheGameAreDroppedWithANotice() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.backend.serverRemove(5)
            harness.pass(3.seconds)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))

            syncNow(harness)

            assertEquals(LibraryFailure.ChangeNotSaved, harness.failure())
            assertEquals(true, harness.backend.hasTombstone(5), "the phone sends no status, so it stays removed")
            assertEquals(0, harness.pendingRows().size)
            assertEquals(LogRead.Gone, harness.logs.read(5))
        }

    @Test
    fun notesThatARemovalMadeLaterElsewhereWinsOverAreDroppedWithANotice() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(3.seconds)
            harness.backend.serverRemove(5)

            syncNow(harness)

            assertEquals(LibraryFailure.ChangeNotSaved, harness.failure())
            assertEquals(true, harness.backend.hasTombstone(5))
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aSaveForAGameThatLeftTheCollectionSaysSoAndQueuesNothing() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.repository.removeFromCollection(5)
            harness.settle()

            val saved = harness.save(5, LibraryEntryChange(notes = text("Mine")))

            assertEquals(LogSave.Failed(LogProblem.NotInCollection), saved)
            assertEquals(true, assertNotNull(harness.pendingEntry(5)).removed, "the removal alone waits")
        }

    private suspend fun Harness.removeAndUndo(gameId: Long) {
        repository.removeFromCollection(gameId)
        settle()
        repository.undo(assertNotNull(repository.notice.value).id)
        settle()
    }

    @Test
    fun aNoteClearedBeforeARemovalIsStillClearedAfterUndo() =
        harnessTest { harness ->
            harness.playingAndOffline(5, mapOf("notes" to text("Secret"), "rating" to text("love")))
            assertEquals(LogSave.Saved, harness.save(5, LibraryEntryChange(notes = JsonNull)))

            harness.removeAndUndo(5)
            assertEquals("", harness.log(5).notes)
            syncNow(harness)

            assertNull(harness.serverField(5, "notes"))
            assertEquals("love", harness.serverField(5, "rating"))
            assertEquals("", harness.log(5).notes)
        }

    @Test
    fun newAndClearedDatesSurviveARemovalAndItsUndo() =
        harnessTest { harness ->
            val dates = mapOf("started_on" to text("2026-01-05"), "finished_on" to text("2026-02-01"))
            harness.playingAndOffline(5, dates)
            harness.save(5, LibraryEntryChange(startedOn = text("2026-03-01"), finishedOn = JsonNull))

            harness.removeAndUndo(5)
            syncNow(harness)

            assertEquals(
                "2026-03-01" to null,
                harness.serverField(5, "started_on") to harness.serverField(5, "finished_on"),
            )
            assertNull(harness.failure())
        }

    @Test
    fun aClearMadeJustBeforeARemovalOnlineIsSentAfterUndo() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(5, "playing", mapOf("notes" to text("Secret")))
            harness.signInAndSync()
            harness.repository.readGame(5)
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(notes = JsonNull))
            harness.pass(1.seconds)

            harness.removeAndUndo(5)
            harness.pass(LONG_WAIT)

            assertNull(harness.serverField(5, "notes"))
        }

    @Test
    fun aClearStaysClearedWhenTheRemovalMayHaveReachedTheServer() {
        listOf(Scripted.Unreachable, Scripted.LostAfterApply).forEach { loss ->
            harnessTest { harness ->
                harness.playingAndOffline(5, mapOf("notes" to text("Secret"), "rating" to text("love")))
                harness.save(5, LibraryEntryChange(notes = JsonNull))
                harness.pass(3.seconds)
                harness.backend.script = { route, _ -> loss.takeIf { route == "POST sync" } ?: Scripted.Unreachable }
                harness.repository.removeFromCollection(5)
                harness.pass(1.minutes)

                harness.repository.undo(assertNotNull(harness.repository.notice.value).id)
                syncNow(harness)

                assertNull(harness.serverField(5, "notes"), "$loss")
                assertEquals("love", harness.serverField(5, "rating"), "$loss")
                assertEquals("", harness.log(5).notes, "$loss")
            }
        }
    }

    @Test
    fun undoOfARemovalTheServerNeverHeardOfQueuesNothingNew() =
        harnessTest { harness ->
            harness.playingAndOffline(5, mapOf("notes" to text("Old"), "rating" to text("love")))

            harness.removeAndUndo(5)

            assertEquals(emptyList(), harness.pendingRows())
            assertEquals("Old", harness.log(5).notes)
            harness.backend.serverSetStatus(5, "playing", mapOf("notes" to text("Web")))
            syncNow(harness)
            assertEquals("Web", harness.serverField(5, "notes"))
        }

    @Test
    fun undoOfARemovalTheServerNeverHeardOfLeavesTheWaitingChangeAsItWas() =
        harnessTest { harness ->
            harness.playingAndOffline(5, mapOf("notes" to text("Old")))
            harness.save(5, LibraryEntryChange(rating = text("love")))
            harness.pass(3.seconds)
            val before = assertNotNull(harness.pendingEntry(5))
            harness.pass(1.minutes)

            harness.removeAndUndo(5)

            val after = assertNotNull(harness.pendingEntry(5))
            assertEquals(before.fields to before.modifiedAt, after.fields to after.modifiedAt)
        }

    @Test
    fun aGameAddedOfflineKeepsItsLogThroughARemovalAndItsUndo() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            harness.save(5, LibraryEntryChange(notes = text("Mine")))

            harness.removeAndUndo(5)
            syncNow(harness)

            assertEquals("Mine", harness.serverField(5, "notes"))
            assertEquals("Mine", harness.log(5).notes)
        }

    @Test
    fun laterNotesFromAnotherDeviceWinOverOlderOnesSentAfterANewVerdict() =
        harnessTest { harness ->
            harness.playingAndOffline(5, mapOf("notes" to text("Old")))
            harness.save(5, LibraryEntryChange(notes = text("Phone")))
            harness.pass(1.minutes)
            harness.backend.serverSetStatus(5, "playing", mapOf("notes" to text("Web, later")))
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(rating = text("love")))

            syncNow(harness)

            assertEquals("Web, later", harness.serverField(5, "notes"))
            assertEquals("love", harness.serverField(5, "rating"))
            assertEquals("Web, later", harness.log(5).notes)
        }

    @Test
    fun aFieldSavedAgainAsItWaitsKeepsItsTime() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("Phone")))
            harness.pass(1.minutes)
            harness.backend.serverSetStatus(5, "playing", mapOf("notes" to text("Web, later")))
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(notes = text("Phone"), rating = text("love")))

            syncNow(harness)

            assertEquals("Web, later", harness.serverField(5, "notes"))
            assertEquals("love", harness.serverField(5, "rating"))
        }

    @Test
    fun theStartAndTheFinishGoTogetherAtTheNewerTime() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(startedOn = text("2026-12-10")))
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(rating = text("love")))
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(finishedOn = text("2026-12-12")))
            harness.backend.requests.clear()

            syncNow(harness)

            val dated =
                harness.backend.received
                    .filter { "started_on" in it.fields.orEmpty() }
                    .last()
            assertEquals(setOf("started_on", "finished_on"), dated.fields?.keys)
            assertEquals(
                "2026-12-10" to "2026-12-12",
                harness.serverField(5, "started_on") to harness.serverField(5, "finished_on"),
            )
        }

    @Test
    fun whatWasChangedBeforeTheStatusOfAGameRemovedElsewhereIsNotRefused() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            // Another device removed the game before the phone's edits, which the phone does not know.
            harness.backend.serverRemove(5)
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(1.minutes)
            harness.repository.setStatus(5, LibraryStatus.Completed)

            syncNow(harness)

            assertNull(harness.failure())
            assertEquals("Mine", harness.serverField(5, "notes"))
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aNewGameTheServerCannotTakeSaysWhy() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.backend.outcome = { change ->
                ("rejected" to "library_full").takeIf { "status" in change.fields.orEmpty() }
            }

            syncNow(harness)

            assertIs<LibraryFailure.LibraryFull>(harness.failure())
            assertEquals(LogRead.Gone, harness.logs.read(5))
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aRefusedPairOfDatesLeavesNotesChangedAtAnotherTimeToBeSaved() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(startedOn = text("2026-12-20"), finishedOn = text("2026-12-25")))
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(3.seconds)
            harness.backend.serverSetStatus(5, "playing", mapOf("finished_on" to text("2026-12-01")))

            syncNow(harness)

            assertEquals("Mine", harness.serverField(5, "notes"))
            assertEquals(null to "2026-12-01", harness.log(5).startedOn to harness.log(5).finishedOn)
            assertEquals(LibraryFailure.DatesNotSaved, harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun aDayTheWholeRequestIsRefusedForTakesBackOnlyTheDates() {
        listOf("invalid_started_on", "invalid_finished_on").forEach { code ->
            harnessTest { harness ->
                harness.playingAndOffline(5)
                harness.save(5, LibraryEntryChange(startedOn = text("2026-12-20"), notes = text("Mine")))
                harness.backend.refuseBatch = { batch ->
                    Scripted.Status(400, code).takeIf { batch.any { "started_on" in it.fields.orEmpty() } }
                }

                syncNow(harness)

                assertEquals("Mine", harness.serverField(5, "notes"), code)
                assertNull(harness.serverField(5, "started_on"), code)
                assertNull(harness.log(5).startedOn, code)
                assertEquals(LibraryFailure.DatesNotSaved, harness.failure(), code)
                assertEquals(0, harness.pendingRows().size, code)
            }
        }
    }

    @Test
    fun theRequestLimitCountsEveryPartAndAGameIsNeverSplitOverTwoRequests() =
        harnessTest(limits = RunLimits(maxChanges = 3)) { harness ->
            val games = listOf(1L, 2L, 3L)
            games.forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.signInAndSync()
            harness.goOffline()
            harness.pass(3.seconds)
            games.forEach { harness.save(it, LibraryEntryChange(notes = text("Mine $it"))) }
            harness.pass(1.minutes)
            games.forEach { harness.save(it, LibraryEntryChange(rating = text("love"))) }
            harness.backend.bodies.clear()

            syncNow(harness)

            val requests =
                harness.backend.bodies.map { body ->
                    Json.parseToJsonElement(body).jsonObject.getValue("changes").jsonArray.map {
                        it.jsonObject
                            .getValue("igdb_game_id")
                            .jsonPrimitive.content
                            .toLong()
                    }
                }
            assertEquals(listOf(2, 2, 2), requests.map { it.size })
            assertEquals(games, requests.map { it.distinct().single() })
            games.forEach { assertEquals("Mine $it", harness.serverField(it, "notes")) }
        }

    @Test
    fun everyPartOfAChangeSaysTheGameIsKnown() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(rating = text("love")))
            harness.backend.received.clear()
            harness.backend.requests.clear()

            syncNow(harness)

            val sent = harness.backend.received.takeLast(2)
            assertEquals(listOf(setOf("notes"), setOf("rating")), sent.map { it.fields?.keys })
            assertEquals(listOf<Boolean?>(true, true), sent.map { it.known })
        }

    @Test
    fun aDeferredPartKeepsTheWholeChangeWaiting() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.backend.igdbDown = true

            syncNow(harness)

            assertNull(harness.failure(), "nothing was refused")
            assertEquals(setOf("status", "notes"), parseObject(harness.pendingEntry(5)?.fields).keys)

            harness.backend.igdbDown = false
            syncNow(harness)

            assertEquals("Mine", harness.serverField(5, "notes"))
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun anEditWhileThePartsAreOnTheirWayGoesOutAfterwards() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("First")))
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(rating = text("love")))
            val held = sendAndHold(harness)

            harness.save(5, LibraryEntryChange(notes = text("Second")))
            held.complete(Unit)
            harness.backend.gate = { _, _ -> }
            harness.pass(LONG_WAIT)

            assertEquals("Second", harness.serverField(5, "notes"))
            assertEquals("love", harness.serverField(5, "rating"))
            assertEquals("Second", harness.log(5).notes)
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun anOlderServerHoldsEveryPartOfAGameWithANewerField() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))
            harness.pass(1.minutes)
            val digital = JsonObject(mapOf("kind" to text("digital"), "places" to JsonArray(emptyList())))
            harness.save(5, LibraryEntryChange(ownedCopy = digital))
            harness.backend.refuseBatch = { batch ->
                Scripted.Status(400, "unknown_field").takeIf { batch.any { "owned_copy" in it.fields.orEmpty() } }
            }

            syncNow(harness)

            assertNull(harness.serverField(5, "notes"), "no half of the change went alone")
            assertEquals(1, harness.pendingRows().size)

            harness.backend.refuseBatch = { null }
            syncNow(harness)

            assertEquals("Mine", harness.serverField(5, "notes"))
            assertTrue("owned_copy" in harness.backend.entryFields(5))
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun theByteLimitCountsEveryPart() =
        harnessTest(limits = RunLimits(maxBodyBytes = 300)) { harness ->
            val games = listOf(1L, 2L, 3L)
            games.forEach { harness.backend.serverSetStatus(it, "playing") }
            harness.signInAndSync()
            harness.goOffline()
            harness.pass(3.seconds)
            games.forEach { harness.save(it, LibraryEntryChange(notes = text("Mine $it"))) }
            harness.pass(1.minutes)
            games.forEach { harness.save(it, LibraryEntryChange(rating = text("love"))) }
            harness.backend.bodies.clear()

            syncNow(harness)

            assertEquals(3, harness.backend.bodies.size)
            games.forEach { assertEquals("Mine $it", harness.serverField(it, "notes")) }
        }

    @Test
    fun aRemovalElsewhereBeatsAStatusSetBeforeItAndANoteAloneDoesNotBringTheGameBack() =
        harnessTest { harness ->
            harness.playingAndOffline(5)
            harness.repository.setStatus(5, LibraryStatus.Completed)
            harness.settle()
            harness.pass(1.minutes)
            harness.backend.serverRemove(5)
            harness.pass(1.minutes)
            harness.save(5, LibraryEntryChange(notes = text("Mine")))

            syncNow(harness)

            assertEquals(true, harness.backend.hasTombstone(5))
            assertEquals(LogRead.Gone, harness.logs.read(5))
            assertEquals(LibraryFailure.ChangeNotSaved, harness.failure(), "the player is told that it was not saved")
            assertEquals(0, harness.pendingRows().size)
        }
}
