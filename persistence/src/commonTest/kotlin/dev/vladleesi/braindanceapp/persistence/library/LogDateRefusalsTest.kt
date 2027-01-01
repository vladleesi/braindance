// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals

/** A day the server refuses: which of the days it held stay, after an ordinary save and after a game starts over. */
class LogDateRefusalsTest {
    private val held = "2026-03-01" to "2026-03-09"

    private suspend fun Harness.datedAndOffline() =
        playingAndOffline(5, mapOf("started_on" to text(held.first), "finished_on" to text(held.second)))

    private fun Harness.serverDates() = serverField(5, "started_on") to serverField(5, "finished_on")

    private suspend fun Harness.phoneDates() = log(5).startedOn to log(5).finishedOn

    private fun Harness.refuse(
        field: String,
        day: String,
    ) {
        backend.outcome = { change ->
            ("rejected" to "invalid_$field").takeIf { change.fields?.get(field) == text(day) }
        }
    }

    /** What the editor sends when every field is changed at once: it sends both days when either is. */
    private fun everyField(
        startedOn: String,
        finishedOn: String,
    ) = LibraryEntryChange(
        status = text(LibraryStatus.Completed.apiName),
        rating = text("loved"),
        hours = JsonPrimitive(12.0),
        platformId = JsonPrimitive(6),
        startedOn = text(startedOn),
        finishedOn = text(finishedOn),
        notes = text("New"),
        ownedCopy =
            buildJsonObject {
                put("kind", "digital")
                put("places", buildJsonArray { add(JsonPrimitive("steam")) })
            },
        editionId = JsonPrimitive(900L),
        allAchievements = JsonPrimitive(true),
    )

    @Test
    fun aRefusedFinishOfAnOrdinarySaveLeavesTheServersFinish() =
        ordinarySaveIsRefused("finished_on", startedOn = held.first, finishedOn = "2026-05-09")

    @Test
    fun aRefusedStartOfAnOrdinarySaveLeavesTheServersStart() =
        ordinarySaveIsRefused("started_on", startedOn = "2026-02-01", finishedOn = held.second)

    private fun ordinarySaveIsRefused(
        refused: String,
        startedOn: String,
        finishedOn: String,
    ) = harnessTest { harness ->
        harness.datedAndOffline()
        harness.save(5, everyField(startedOn, finishedOn))
        harness.refuse(refused, if (refused == "started_on") startedOn else finishedOn)

        syncNow(harness)

        assertEquals(held, harness.serverDates())
        assertEquals(held, harness.phoneDates())
        assertEquals("New", harness.serverField(5, "notes"))
        assertEquals(LibraryFailure.DatesNotSaved, harness.failure())
        assertEquals(0, harness.pendingRows().size)
    }

    @Test
    fun aDayRefusedAfterTheServerTookTheStartOverLeavesTheDayItTook() =
        harnessTest { harness ->
            harness.datedAndOffline()
            harness.repository.removeFromCollection(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            harness.save(5, LibraryEntryChange(startedOn = text("2026-05-01"), finishedOn = JsonNull))
            val request = sendAndHold(harness)
            harness.save(5, LibraryEntryChange(startedOn = text("2026-05-02"), finishedOn = JsonNull))
            harness.refuse("started_on", "2026-05-02")

            request.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals("2026-05-01" to null, harness.serverDates())
            assertEquals("2026-05-01" to null, harness.phoneDates())
            assertEquals(LibraryFailure.DatesNotSaved, harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }

    @Test
    fun anOlderAnswerDoesNotEndTheStartOverOfAGameAddedAgainMeanwhile() =
        harnessTest { harness ->
            harness.datedAndOffline()
            harness.save(5, LibraryEntryChange(notes = text("Before")))
            val request = sendAndHold(harness)
            harness.repository.removeFromCollection(5)
            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            harness.save(5, LibraryEntryChange(startedOn = text("2026-05-01"), finishedOn = JsonNull))
            harness.refuse("started_on", "2026-05-01")

            request.complete(Unit)
            harness.pass(LONG_WAIT)

            assertEquals(null to null, harness.serverDates())
            assertEquals(null to null, harness.phoneDates())
            assertEquals(LibraryFailure.DatesNotSaved, harness.failure())
            assertEquals(0, harness.pendingRows().size)
        }
}
