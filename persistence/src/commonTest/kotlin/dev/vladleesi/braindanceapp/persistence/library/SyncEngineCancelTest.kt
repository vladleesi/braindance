// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.persistence.BraindanceDatabase
import dev.vladleesi.braindanceapp.persistence.newTestDatabaseFiles
import dev.vladleesi.braindanceapp.persistence.open
import dev.vladleesi.braindanceapp.persistence.removeEverything
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A run that a flush (or a session end) cancels has committed the steps it finished. What those steps left for the
 * player, the games the server changed and a list that is gone, must reach the repository with the cancellation, since
 * the report that would have carried it never comes (decision L2, C2 review R8).
 */
class SyncEngineCancelTest {
    /** Runs [body] with an engine over a real database whose run is cancelled at the second page of the feed. */
    private fun engineTest(body: suspend TestScope.(Setup) -> Unit): TestResult =
        runTest {
            val files = newTestDatabaseFiles()
            val dispatcher = StandardTestDispatcher(testScheduler)
            val database = files.open(dispatcher)
            val clock = TestClock(testScheduler)
            val backend = FakeSyncBackend { clock.now().toEpochMilliseconds() }
            val store = LibraryStore(database, clock)
            store.initialize("user-a")
            val cancelled = mutableListOf<RunReport>()
            val engine =
                SyncEngine(
                    store,
                    LibraryReads(database),
                    LibraryRemote(mockBackendClient(dispatcher) { backend.handle(this, it) }),
                    clock,
                    epoch = { 0 },
                    endSession = {},
                    limits = RunLimits(pageSize = 1),
                    onCancelled = { cancelled += it },
                    analytics = noAnalytics,
                )
            try {
                body(Setup(engine, store, database, backend, cancelled))
            } finally {
                database.close()
                files.removeEverything()
            }
        }

    private class Setup(
        val engine: SyncEngine,
        val store: LibraryStore,
        val database: BraindanceDatabase,
        val backend: FakeSyncBackend,
        val cancelled: List<RunReport>,
    )

    /** Runs the engine and cancels it when the feed is asked for its second page. */
    private suspend fun TestScope.runCancelledAtTheSecondPage(setup: Setup): Job {
        setup.backend.requests.clear()
        lateinit var job: Job
        setup.backend.gate = { route, _ ->
            if (route == "GET changes" && setup.backend.count("GET changes") == 2) {
                job.cancel()
                awaitCancellation()
            }
        }
        job = launch { setup.engine.run(RunKind.Auto, startedEpoch = 0) }
        runCurrent()
        return job
    }

    @Test
    fun theGamesTheServerChangedBeforeTheCancellationAreHandedOn() =
        engineTest { setup ->
            setup.backend.serverSetStatus(1, "playing")
            setup.backend.serverSetStatus(2, "playing")

            runCancelledAtTheSecondPage(setup).join()

            val report = assertNotNull(setup.cancelled.singleOrNull(), "the cancelled run reported once")
            assertEquals(RunOutcome.Interrupted, report.outcome)
            assertTrue(report.serverChanged, "the page it committed changed what the player sees")
            assertEquals(setOf(1L), report.touchedGames)
            assertNull(report.rejection)
            assertEquals(false, report.listGone)
        }

    @Test
    fun aListThatWentBeforeTheCancellationIsHandedOn() =
        engineTest { setup ->
            setup.backend.serverCreateList(LIST_A, "First")
            setup.engine.run(RunKind.Auto, startedEpoch = 0)
            setup.store.setOnList(LIST_A, 1, true)
            // The change waits for its turn, as after a refusal, so that the pull is what tells of the deleted list.
            setup.database
                .queue()
                .due(Long.MAX_VALUE, 10)
                .forEach { setup.store.defer(it) }
            setup.backend.serverDeleteList(LIST_A)
            setup.backend.serverSetStatus(10, "playing")
            setup.backend.serverSetStatus(11, "playing")

            runCancelledAtTheSecondPage(setup).join()

            val report = assertNotNull(setup.cancelled.singleOrNull(), "the cancelled run reported once")
            assertTrue(report.listGone, "the player is told the list is gone")
        }

    @Test
    fun aRunThatCommittedNothingHandsNothingOn() =
        engineTest { setup ->
            setup.backend.serverSetStatus(1, "playing")
            setup.backend.gate = { route, _ ->
                if (route == "GET changes") awaitCancellation()
            }
            val job = launch { setup.engine.run(RunKind.Auto, startedEpoch = 0) }
            runCurrent()
            job.cancel()
            job.join()

            assertEquals(emptyList(), setup.cancelled)
        }
}
