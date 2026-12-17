// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import dev.vladleesi.braindanceapp.data.auth.AuthState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.time.TestTimeSource

/** A signed-in repository over a fake backend, on one test scheduler, for tests that script races and failures. */
@OptIn(ExperimentalCoroutinesApi::class)
internal abstract class RepositoryFixture {
    protected val dispatcher = StandardTestDispatcher()
    protected val backend = FakeLibraryBackend(dispatcher)
    protected val session = MutableStateFlow<AuthState>(AuthState.SignedIn("ann"))
    protected val time = TestTimeSource()

    /** How often the repository asked to end the session. */
    protected var sessionEndedCalls = 0
    protected val scope = CoroutineScope(dispatcher + SupervisorJob())
    protected val repository =
        RemoteLibraryRepository(
            remote = backend.remote,
            sessions = session,
            endSession = { sessionEndedCalls += 1 },
            scope = scope,
            timeSource = time,
        )

    protected fun test(block: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                block()
            } finally {
                repository.close()
                scope.coroutineContext[Job]?.cancel()
            }
        }

    protected fun record(gameId: Long = GAME) = repository.memory.value.games[gameId]

    protected fun noticeContent() = repository.notice.value?.content

    /** Reads the game once, so the repository knows where it stands. */
    protected suspend fun TestScope.known(gameId: Long = GAME) {
        repository.readGame(gameId)
        advanceUntilIdle()
    }

    protected companion object {
        const val GAME = 7L
    }
}

/** A session whose current value changes without ever telling a collector. */
internal class UnnotifiedSession(
    var current: AuthState,
) : StateFlow<AuthState> {
    override val value: AuthState get() = current
    override val replayCache: List<AuthState> get() = listOf(current)

    override suspend fun collect(collector: FlowCollector<AuthState>): Nothing = awaitCancellation()
}
