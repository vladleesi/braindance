// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibraryOutbox
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.persistence.DatabaseFiles
import dev.vladleesi.braindanceapp.persistence.newTestDatabaseFiles
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountUiState
import dev.vladleesi.braindanceapp.ui.viewmodels.AccountViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.SignOutGate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.time.Duration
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

/** Every state a view model published, so that a test sees the order and not only the last one. */
internal class StateTrail(
    val states: List<AccountUiState>,
) {
    /** The gates in the order they showed, each kind of change once: null is no gate. */
    val gates: List<SignOutGate?>
        get() {
            val shown = mutableListOf<SignOutGate?>()
            states.forEach { state ->
                if (shown.isEmpty() || shown.last() != state.signOutGate) shown += state.signOutGate
            }
            return shown
        }

    val everyGateWas: Set<SignOutGate?> get() = states.map { it.signOutGate }.toSet()
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.trailOf(viewModel: AccountViewModel): StateTrail {
    val states = mutableListOf<AccountUiState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect { states += it } }
    return StateTrail(states)
}

/** An outbox that writes what is asked of it into [calls], so that a test sees the order against the requests. */
internal class RecordingOutbox(
    private val inner: LibraryOutbox,
    private val calls: MutableList<String>,
) : LibraryOutbox by inner {
    override suspend fun flush(timeout: Duration): FlushResult {
        calls += "flush"
        return inner.flush(timeout)
    }

    override fun forgetPendingOnSessionEnd() {
        calls += "forget"
        inner.forgetPendingOnSessionEnd()
    }

    override fun keepCountingPending() {
        calls += "keep"
        inner.keepCountingPending()
    }
}

/** The position in [log] of each request of [route], in order. */
internal fun List<String>.positionsOf(route: String): List<Int> = indices.filter { this[it] == route }

/**
 * A token store that can be slow: a read takes [readDelay] of virtual time, as a Keystore that is slow to answer does,
 * and clearing waits for [clearGate], as a write to a disk that is busy does.
 */
internal class SlowTokenStore : MemoryTokenStore() {
    var readDelay: Duration = Duration.ZERO
    var clearGate: CompletableDeferred<Unit>? = null

    override suspend fun read() = super.read().also { delay(readDelay) }

    override suspend fun clear() {
        clearGate?.await()
        super.clear()
    }
}
