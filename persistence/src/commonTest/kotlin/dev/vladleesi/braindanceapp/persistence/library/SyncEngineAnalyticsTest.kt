// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.persistence.newTestDatabaseFiles
import dev.vladleesi.braindanceapp.persistence.open
import dev.vladleesi.braindanceapp.persistence.removeEverything
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * What the sync engine reports, with the engine run by hand over a real database and the fake backend: a run that is
 * cancelled while it commits an answer, and the retry of a change whose answer was lost and which the player changed
 * before it was sent again, which the harness's own timers do not let a test reach.
 */
class SyncEngineAnalyticsTest {
    private class Setup(
        val engine: SyncEngine,
        val store: LibraryStore,
        val backend: FakeSyncBackend,
        val analytics: RecordingAnalytics,
        val cancelled: List<RunReport>,
    )

    private fun engineTest(
        epoch: (Setup?) -> Int = { 0 },
        deviceAhead: Duration = Duration.ZERO,
        body: suspend TestScope.(Setup) -> Unit,
    ): TestResult =
        runTest {
            val files = newTestDatabaseFiles()
            val dispatcher = StandardTestDispatcher(testScheduler)
            val database = files.open(dispatcher)
            val serverClock = TestClock(testScheduler)
            val backend = FakeSyncBackend { serverClock.now().toEpochMilliseconds() }
            // The device's clock may be ahead of the server's: its changes are dated then.
            val clock =
                object : Clock {
                    override fun now() = serverClock.now() + deviceAhead
                }
            val store = LibraryStore(database, clock)
            store.initialize("user-a")
            val analytics = RecordingAnalytics()
            val cancelled = mutableListOf<RunReport>()
            var setup: Setup? = null
            val engine =
                SyncEngine(
                    store,
                    LibraryReads(database),
                    LibraryRemote(mockBackendClient(dispatcher) { backend.handle(this, it) }),
                    clock,
                    epoch = { epoch(setup) },
                    endSession = {},
                    onCancelled = { cancelled += it },
                    analytics = analytics,
                )
            setup = Setup(engine, store, backend, analytics, cancelled)
            try {
                body(checkNotNull(setup))
            } finally {
                database.close()
                files.removeEverything()
            }
        }

    @Test
    fun aCancellationDuringTheCommitOfAnAnswerStillReportsItsAdd() {
        lateinit var job: Job
        var commits = 0
        // The engine asks for the epoch at the start of every commit: the first is the answer to the push, and the
        // cancellation arrives while it is being committed.
        engineTest(epoch = { if (commits++ == 0) job.cancel().let { 0 } else 0 }) { setup ->
            setup.store.setStatus(5, "playing", null)
            job = launch { setup.engine.run(RunKind.Flush, startedEpoch = 0) }
            runCurrent()
            job.join()

            assertEquals(mapOf(5L to "playing"), setup.backend.liveEntries(), "the server applied it")
            assertEquals(0, setup.store.pendingCount(), "and the device committed the answer")
            assertNotNull(setup.cancelled.singleOrNull(), "the run was cancelled")
            assertEquals(listOf("library_add" to mapOf("status" to "playing")), setup.analytics.reported)
        }
    }

    @Test
    fun anAddMadeOnAPhoneWhoseClockIsAheadOfTheServersIsCounted() =
        engineTest(deviceAhead = 3.seconds) { setup ->
            setup.store.setStatus(5, "playing", null)
            advanceTimeBy(1.seconds)
            setup.engine.run(RunKind.Flush, startedEpoch = 0)

            assertEquals(mapOf(5L to "playing"), setup.backend.liveEntries())
            assertEquals(listOf("library_add" to mapOf("status" to "playing")), setup.analytics.reported)
        }

    @Test
    fun anAddAfterARemovalIsNotCountedWhileThePhonesClockIsAheadOfTheServers() =
        engineTest(deviceAhead = 3.seconds) { setup ->
            setup.store.setStatus(5, "playing", null)
            setup.engine.run(RunKind.Flush, startedEpoch = 0)
            advanceTimeBy(1.seconds)
            setup.store.removeEntry(5)
            setup.engine.run(RunKind.Flush, startedEpoch = 0)
            advanceTimeBy(1.seconds)

            setup.store.setStatus(5, "backlog", null)
            setup.engine.run(RunKind.Flush, startedEpoch = 0)

            assertEquals(mapOf(5L to "backlog"), setup.backend.liveEntries())
            assertEquals(3L, setup.backend.entryVersion(5), "the entry is revived above version 1")
            assertEquals(listOf("library_add" to mapOf("status" to "playing")), setup.analytics.reported)
        }

    @Test
    fun aChangeOfAGameAnotherDeviceAddedAndNeverChangedAnswersAboveVersionOneAndCountsNothing() =
        engineTest(deviceAhead = 3.seconds) { setup ->
            setup.backend.game(5)
            setup.backend.serverSetStatus(5, "playing")
            assertEquals(1L, setup.backend.entryVersion(5), "the other device's add is at version 1")
            setup.store.setStatus(5, "completed", null)
            advanceTimeBy(1.seconds)
            setup.engine.run(RunKind.Flush, startedEpoch = 0)

            assertEquals(mapOf(5L to "completed"), setup.backend.liveEntries())
            assertEquals(2L, setup.backend.entryVersion(5), "our change is at version 2")
            assertEquals(emptyList(), setup.analytics.reported)
        }

    @Test
    fun anAddWhoseAnswerWasLostAndThatTheGameThenChangedIsNotCountedWhenItIsSentAgain() =
        engineTest { setup ->
            setup.store.setStatus(5, "playing", null)
            // Every try of the client's own retries is cut too, as when the connection drops for a while.
            setup.backend.script = { _, _ -> Scripted.LostAfterApply }
            setup.engine.run(RunKind.Flush, startedEpoch = 0)
            setup.backend.script = { _, _ -> null }
            assertEquals(mapOf(5L to "playing"), setup.backend.liveEntries(), "the server applied the first send")
            assertEquals(1, setup.store.pendingCount(), "and the device never heard")

            setup.store.setStatus(5, "completed", null)
            setup.engine.run(RunKind.Flush, startedEpoch = 0)

            assertEquals(mapOf(5L to "completed"), setup.backend.liveEntries())
            assertEquals(0, setup.store.pendingCount())
            assertEquals(emptyList(), setup.analytics.reported, "the entry was there: its added_at is older")
        }

    @Test
    fun anAddWhoseAnswerWasLostAndThatIsMovedAcrossBeforeTheDeviceHeardOfTheGameIsCountedOnceWithTheNewStatus() =
        engineTest { setup ->
            setup.store.setStatus(5, "wishlist", null)
            setup.backend.script = { _, _ -> Scripted.LostAfterApply }
            setup.engine.run(RunKind.Flush, startedEpoch = 0)
            setup.backend.script = { _, _ -> null }
            assertEquals(emptyList(), setup.analytics.reported)

            // The move starts added_at again at the change's own time, which the device cannot tell from a new add.
            advanceTimeBy(1.seconds)
            setup.store.setStatus(5, "playing", null)
            setup.engine.run(RunKind.Flush, startedEpoch = 0)

            assertEquals(mapOf(5L to "playing"), setup.backend.liveEntries())
            assertEquals(listOf("library_add" to mapOf("status" to "playing")), setup.analytics.reported)
        }

    @Test
    fun aPublicListWhoseCreateAnswerWasLostAndThatWasRenamedIsNotCountedWhenItIsSentAgain() =
        engineTest { setup ->
            setup.store.createList(LIST_A, "Co-op", null)
            setup.store.setListPublic(LIST_A, true)
            setup.backend.script = { _, _ -> Scripted.LostAfterApply }
            setup.engine.run(RunKind.Flush, startedEpoch = 0)
            setup.backend.script = { _, _ -> null }
            assertEquals(true, setup.backend.listIsPublic(LIST_A), "the server made it public on the first send")

            setup.store.editList(LIST_A, "Renamed", null)
            setup.engine.run(RunKind.Flush, startedEpoch = 0)

            assertEquals("Renamed", setup.backend.listName(LIST_A))
            assertEquals(emptyList(), setup.analytics.reported, "the list was there: it is at version 2")
        }

    @Test
    fun aListThatWasNeverSentIsCountedWhateverTheGameDidInBetween() =
        engineTest { setup ->
            setup.store.createList(LIST_A, "Co-op", null)
            setup.backend.script = { _, _ -> Scripted.Unreachable }
            setup.engine.run(RunKind.Flush, startedEpoch = 0)
            setup.backend.script = { _, _ -> null }
            setup.store.setListPublic(LIST_A, true)
            setup.engine.run(RunKind.Flush, startedEpoch = 0)

            assertEquals(
                listOf("list_create" to emptyMap(), "make_public" to mapOf("content_type" to "list")),
                setup.analytics.reported,
            )
        }

    @Test
    fun aGameAddedBackWithANoteWrittenLaterIsCounted() =
        engineTest { setup ->
            // The server holds a removal, so the add answers above version 1, and only its time tells it was made now.
            setup.backend.game(5)
            setup.backend.serverSetStatus(5, "playing")
            setup.backend.serverRemove(5)
            advanceTimeBy(1.seconds)
            setup.store.setStatus(5, "backlog", null)
            advanceTimeBy(1.seconds)
            setup.store.saveLog(5, JsonObject(mapOf("notes" to JsonPrimitive("Mine")))) { false }

            setup.engine.run(RunKind.Flush, startedEpoch = 0)

            assertEquals(mapOf(5L to "backlog"), setup.backend.liveEntries())
            assertEquals(listOf("library_add" to mapOf("status" to "backlog")), setup.analytics.reported)
        }
}
