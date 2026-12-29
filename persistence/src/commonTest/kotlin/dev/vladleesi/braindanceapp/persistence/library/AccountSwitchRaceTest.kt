// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.persistence.newTestDatabaseFiles
import dev.vladleesi.braindanceapp.persistence.open
import dev.vladleesi.braindanceapp.persistence.removeEverything
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class AccountSwitchRaceTest {
    @Test
    fun aPullForTheFirstAccountThatFinishesAfterTheSecondAdoptedWritesNothing() =
        harnessTest { harness ->
            harness.backend.serverSetStatus(1, "playing")
            val held = CompletableDeferred<Unit>()
            harness.backend.gate = { route, index -> if (route == "GET changes" && index == 1) held.await() }
            harness.signIn("user-a")
            harness.pass(2.seconds)

            // The first account's feed answer is still on its way when the second signs in.
            harness.backend.serverRemove(1)
            harness.backend.serverSetStatus(2, "backlog")
            harness.signIn("user-b")
            held.complete(Unit)
            harness.pass(30.seconds)

            assertNull(harness.entry(1), "nothing of the first account's pull reached the second's database")
            assertEquals("user-b", harness.syncState().ownerUserId)
            assertEquals(
                listOf(2L),
                harness.repository
                    .page()
                    .value()
                    .items
                    .map { it.gameId },
            )
        }

    @Test
    fun aRunDoesNotCommitAfterItsAccountChanged() =
        runTest {
            val files = newTestDatabaseFiles()
            val dispatcher = StandardTestDispatcher(testScheduler)
            val database = files.open(dispatcher)
            val clock = TestClock(testScheduler)
            val backend = FakeSyncBackend { clock.now().toEpochMilliseconds() }
            backend.serverSetStatus(1, "playing")
            var epoch = 0
            // The answer arrives, and in that moment the session ends: the engine's own check is all that is left.
            backend.gate = { route, _ -> if (route == "GET changes") epoch = 1 }
            val store = LibraryStore(database, clock)
            store.initialize("user-a")
            val engine =
                SyncEngine(
                    store,
                    LibraryReads(database),
                    LibraryRemote(mockBackendClient(dispatcher) { backend.handle(this, it) }),
                    clock,
                    epoch = { epoch },
                    endSession = {},
                    analytics = noAnalytics,
                )
            try {
                val report = engine.run(RunKind.Auto, startedEpoch = 0)

                assertEquals(RunOutcome.Interrupted, report.outcome)
                assertEquals(0, database.entries().countOnShelves())
                assertNull(store.syncState()?.cursor)
            } finally {
                database.close()
                files.removeEverything()
            }
        }

    /** T7: a run of an account that is no longer current, refused late, ends nobody's session. */
    @Test
    fun aRefusalThatArrivesAfterTheAccountChangedEndsNoSession() =
        runTest {
            val files = newTestDatabaseFiles()
            val dispatcher = StandardTestDispatcher(testScheduler)
            val database = files.open(dispatcher)
            val clock = TestClock(testScheduler)
            val backend = FakeSyncBackend { clock.now().toEpochMilliseconds() }
            var epoch = 0
            var ended = 0
            backend.script = { route, _ ->
                if (route == "GET changes") {
                    // The page's account changed while this answer was on its way.
                    epoch = 1
                    Scripted.Status(401)
                } else {
                    null
                }
            }
            val store = LibraryStore(database, clock)
            store.initialize("user-a")
            val engine =
                SyncEngine(
                    store,
                    LibraryReads(database),
                    LibraryRemote(mockBackendClient(dispatcher) { backend.handle(this, it) }),
                    clock,
                    epoch = { epoch },
                    endSession = { ended += 1 },
                    analytics = noAnalytics,
                )
            try {
                engine.run(RunKind.Auto, startedEpoch = 0)
                assertEquals(0, ended, "the late 401 of the first account did not end the second's session")

                epoch = 0
                backend.script = { route, _ -> if (route == "GET changes") Scripted.Status(401) else null }
                engine.run(RunKind.Auto, startedEpoch = 0)
                assertEquals(1, ended, "a refusal while the account is still current ends it")
            } finally {
                database.close()
                files.removeEverything()
            }
        }
}
