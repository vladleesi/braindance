// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * A run of one account that reports after another account was adopted must change nothing of the new account's
 * controller: not its backoff, its status, or the failure it remembers (decision S8). A flush takes over only a run
 * that is still going: a run that has finished keeps its report, and a run cancelled for a flush is not put back
 * once the session it ran for has ended (decision L2).
 */
class SyncControllerEpochTest {
    private fun TestScope.controllerFor(
        reportEpoch: Int,
        currentEpoch: Int,
        reports: MutableList<RunReport>,
    ): SyncController =
        SyncController(
            scope = backgroundScope,
            clock = TestClock(testScheduler),
            random = Random(1),
            execute = {
                RunReport(
                    epoch = reportEpoch,
                    outcome = RunOutcome.Failed(LibraryFailure.Other, retryAfter = null),
                    rejection = null,
                    serverChanged = false,
                    touchedGames = emptySet(),
                    listGone = false,
                    moreWork = false,
                    nextAttemptAt = null,
                    requests = 1,
                )
            },
            onReport = { _, report -> reports += report },
            pendingCount = { 0 },
            epoch = { currentEpoch },
        ).also {
            it.start()
            it.adopted(retryAt = null)
            advanceTimeBy(1.seconds)
            runCurrent()
        }

    @Test
    fun aFailureOfTheCurrentAccountBacksOffTheController() =
        runTest {
            val reports = mutableListOf<RunReport>()
            val controller = controllerFor(reportEpoch = 3, currentEpoch = 3, reports = reports)

            assertEquals(1, reports.size)
            assertEquals(1, controller.failureCount())
            assertEquals(SyncStatus.Failed(LibraryFailure.Other, 0), controller.status.value)
        }

    @Test
    fun aFailureOfAnOlderAccountLeavesTheNewControllerAsItWas() =
        runTest {
            val reports = mutableListOf<RunReport>()
            val controller = controllerFor(reportEpoch = 2, currentEpoch = 3, reports = reports)

            assertEquals(1, reports.size, "the repository is still told, and drops the report itself")
            assertEquals(0, controller.failureCount())
            assertEquals(false, controller.backoffActive())
            assertEquals(SyncStatus.Idle, controller.status.value)
            assertNull(controller.lastFailure)
        }

    private fun finishedReport(rejection: LibraryFailure? = null) =
        RunReport(
            epoch = 0,
            outcome = RunOutcome.Finished,
            rejection = rejection,
            serverChanged = false,
            touchedGames = emptySet(),
            listGone = false,
            moreWork = false,
            nextAttemptAt = null,
            requests = 1,
        )

    @Test
    fun aFlushAskedForAsARunEndsDoesNotPutThatRunBack() =
        runTest {
            val reports = mutableListOf<Pair<RunKind, RunReport>>()
            var autoRuns = 0
            lateinit var controller: SyncController
            controller =
                SyncController(
                    scope = backgroundScope,
                    clock = TestClock(testScheduler),
                    random = Random(1),
                    execute = { kind ->
                        if (kind == RunKind.Auto) {
                            autoRuns += 1
                            // The flush is asked for as this run returns, before the loop has read its report.
                            if (autoRuns == 1) backgroundScope.launch { controller.request(RunKind.Flush) }
                        }
                        val rejected = kind == RunKind.Auto && autoRuns == 1
                        finishedReport(if (rejected) LibraryFailure.GameNotAddable else null)
                    },
                    onReport = { kind, report -> reports += kind to report },
                    pendingCount = { 0 },
                    epoch = { 0 },
                )
            controller.start()
            controller.adopted(retryAt = null)
            advanceTimeBy(30.seconds)
            runCurrent()

            assertTrue(
                reports.any { it.second.rejection == LibraryFailure.GameNotAddable },
                "the finished run's report, with its rejection, reached the repository: ${reports.map { it.first }}",
            )
            assertEquals(1, autoRuns, "the run that finished was not run again")
        }

    @Test
    fun aRunACancelledFlushTookOverIsNotPutBackAfterTheSessionEnded() =
        runTest {
            var autoRuns = 0
            lateinit var controller: SyncController
            controller =
                SyncController(
                    scope = backgroundScope,
                    clock = TestClock(testScheduler),
                    random = Random(1),
                    execute = { kind ->
                        if (kind == RunKind.Auto) {
                            autoRuns += 1
                            if (autoRuns == 1) {
                                backgroundScope.launch { controller.request(RunKind.Flush) }
                                try {
                                    awaitCancellation()
                                } finally {
                                    // The session ends while the flush's cancellation is still being carried out.
                                    controller.reset()
                                }
                            }
                        }
                        finishedReport()
                    },
                    onReport = { _, _ -> },
                    pendingCount = { 0 },
                    epoch = { 0 },
                )
            controller.start()
            val waiting = async { controller.request(RunKind.Auto) }
            controller.adopted(retryAt = null)
            advanceTimeBy(30.seconds)
            runCurrent()

            assertTrue(waiting.isCompleted, "whoever waited for the run was released")
            assertNull(waiting.await(), "with no report, because the session ended")
            assertEquals(1, autoRuns, "and the run was not made again for an account that is gone")
        }
}
