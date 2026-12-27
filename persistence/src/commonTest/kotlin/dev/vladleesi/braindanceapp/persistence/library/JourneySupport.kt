// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.persistence.DatabaseFiles
import dev.vladleesi.braindanceapp.persistence.newTestDatabaseFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.time.Duration.Companion.seconds

/**
 * Runs [body] as a sign-out journey: the app's own session manager, the account page's view model on the test's
 * scheduler as the main dispatcher, and a harness over real database files that is cleaned up afterwards.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun journeyTest(
    files: DatabaseFiles = newTestDatabaseFiles(),
    tokenStore: MemoryTokenStore = MemoryTokenStore(),
    body: suspend TestScope.(Harness) -> Unit,
): TestResult =
    runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val harness = Harness(this, files = files, journey = true, tokenStore = tokenStore)
        try {
            body(harness)
        } finally {
            harness.cleanUp()
            Dispatchers.resetMain()
        }
    }

/** Signs in through the session manager and lets the first sync end. */
internal suspend fun Harness.signedInAndSynced(user: String = "user-a") {
    signInReal(user)
    settle()
    pass(PAST_DEBOUNCE)
}

/** Signs in, then makes [count] changes with no connection, and leaves the logs empty for what comes next. */
internal suspend fun Harness.signedInWithPending(count: Int) {
    signedInAndSynced()
    goOffline()
    (1L..count).forEach { repository.readGame(it) }
    (1L..count).forEach { repository.setStatus(it, LibraryStatus.Playing) }
    pass(3.seconds)
    clearLogs()
}

internal fun Harness.clearLogs() {
    backend.requests.clear()
    backend.requestTimes.clear()
    auth.requests.clear()
    log.clear()
}
