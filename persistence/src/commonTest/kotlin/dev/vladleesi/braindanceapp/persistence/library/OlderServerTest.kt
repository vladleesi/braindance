// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LogRead
import dev.vladleesi.braindanceapp.data.library.LogSave
import dev.vladleesi.braindanceapp.data.library.SyncChange
import kotlinx.coroutines.async
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * A server older than the app, such as after a rollback, refuses a whole request that names a field it does not know.
 * The changes that carry one wait together until a newer server takes them: none is dropped, the other games go on,
 * and however many wait, they cost one refused request a step.
 */
class OlderServerTest {
    private val newerFields = setOf("owned_copy", "edition_id", "all_achievements")

    /** How backend 0.27 reads a batch. */
    private fun older(batch: List<SyncChange>): Scripted? =
        Scripted.Status(400, "unknown_field").takeIf {
            batch.any { change ->
                change.fields?.keys.orEmpty().any {
                    it in
                        newerFields
                }
            }
        }

    private val waitingGames = listOf(5L, 6L, 7L)

    private val editionSaved = LibraryEntryChange(editionId = JsonPrimitive(900L), notes = JsonPrimitive("Mine"))

    /** Three logs an older server cannot take and one it can, saved while offline, and then the older server. */
    private suspend fun Harness.saveForAnOlderServer() {
        (waitingGames + 8L).forEach { backend.serverSetStatus(it, "playing") }
        signInAndSync()
        (waitingGames + 8L).forEach { repository.readGame(it) }
        goOffline()
        pass(3.seconds)
        val logs = OfflineGameLogs(repository)
        waitingGames.forEach { assertEquals(LogSave.Saved, logs.save(it, editionSaved, 0)) }
        assertEquals(LogSave.Saved, logs.save(8, LibraryEntryChange(rating = JsonPrimitive("loved")), 0))
        backend.refuseBatch = ::older
        // Past every backoff the outage gave the changes, so that they are all due at once.
        pass(LONG_WAIT)
        backend.requests.clear()
        goOnline()
        repository.refreshNow()
    }

    private fun Harness.pushes() = backend.count("POST sync")

    private suspend fun Harness.waiting(): List<Long> = pendingRows().map { it.entityKey.toLong() }.sorted()

    @Test
    fun changesAnOlderServerCannotTakeWaitTogetherAndCostOneRequestAStep() =
        harnessTest { harness ->
            harness.saveForAnOlderServer()

            assertEquals(2, harness.pushes(), "the refused batch, then everything the server can take")
            assertEquals(
                "loved",
                harness.backend
                    .entryFields(8)["rating"]
                    ?.jsonPrimitive
                    ?.content,
            )
            assertEquals(waitingGames, harness.waiting(), "none is dropped")
            assertEquals(
                1,
                harness
                    .pendingRows()
                    .map { it.nextAttemptAt }
                    .distinct()
                    .size,
                "one time for all",
            )
            assertTrue(harness.pendingRows().all { it.attempts == 1 && it.sentRevision == null })
            assertNull(harness.failure(), "nothing was lost, so nothing is said")

            // Each step of the backoff, with its jitter: about 5 s, 15 s, 1 min, 5 min and then 15 min.
            listOf(7.seconds, 19.seconds, 73.seconds, 6.minutes, 18.minutes).forEachIndexed { step, wait ->
                harness.pass(wait)
                assertEquals(3 + step, harness.pushes(), "step ${step + 2} cost one request")
                assertEquals(waitingGames, harness.waiting())
            }
        }

    @Test
    fun aWaitingChangeSurvivesARestartAndGoesOutOnceTheServerIsNewEnough() =
        harnessTest { harness ->
            harness.saveForAnOlderServer()
            harness.stop()
            harness.start()
            harness.signInAgain()

            assertEquals(waitingGames, harness.waiting())
            assertEquals(
                "Mine",
                (OfflineGameLogs(harness.repository).read(5) as LogRead.Found).log.notes,
            )

            harness.backend.refuseBatch = { null }
            harness.pass(LONG_WAIT)

            assertEquals(emptyList(), harness.waiting())
            waitingGames.forEach {
                assertEquals(
                    "900",
                    harness.backend
                        .entryFields(it)["edition_id"]
                        ?.jsonPrimitive
                        ?.content,
                )
                assertEquals(
                    "Mine",
                    harness.backend
                        .entryFields(it)["notes"]
                        ?.jsonPrimitive
                        ?.content,
                )
            }
        }

    @Test
    fun anotherSuchChangeJoinsTheOnesWaitingAtTheirTime() =
        harnessTest { harness ->
            harness.saveForAnOlderServer()
            harness.pass(2.minutes)
            val before = harness.pushes()

            OfflineGameLogs(harness.repository).save(8, editionSaved, 0)
            harness.pass(3.seconds)

            assertEquals(before + 1, harness.pushes(), "one refused request for the new change")
            assertEquals(waitingGames + 8, harness.waiting())
            assertEquals(
                1,
                harness
                    .pendingRows()
                    .map { it.nextAttemptAt }
                    .distinct()
                    .size,
            )
        }

    @Test
    fun aRefreshByHandAsksOnceForAllOfThem() =
        harnessTest { harness ->
            harness.saveForAnOlderServer()
            val before = harness.pushes()

            harness.repository.refreshNow()

            assertEquals(before + 1, harness.pushes())
            assertEquals(waitingGames, harness.waiting())
        }

    @Test
    fun signingOutSaysTheWaitingChangesAreNotSavedAfterOneRequest() =
        harnessTest { harness ->
            harness.saveForAnOlderServer()
            val before = harness.pushes()

            val flushed = async { harness.repository.flush(10.seconds) }
            harness.pass(12.seconds)

            assertEquals(3, assertIs<FlushResult.NotSaved>(flushed.await()).pending)
            assertEquals(before + 1, harness.pushes())
        }

    @Test
    fun aMoveOfAnotherGameIsNotHeldUpByThem() =
        harnessTest { harness ->
            harness.saveForAnOlderServer()

            harness.repository.setStatus(8, LibraryStatus.Completed)
            harness.pass(1.minutes)

            assertEquals("completed", harness.backend.liveEntries()[8])
        }

    private fun Harness.signInAgain() {
        settle()
        pass(PAST_DEBOUNCE)
    }
}
