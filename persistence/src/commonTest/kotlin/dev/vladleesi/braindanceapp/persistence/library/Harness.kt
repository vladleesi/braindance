// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.data.library.LibraryOutbox
import dev.vladleesi.braindanceapp.data.library.LibraryRemote
import dev.vladleesi.braindanceapp.persistence.BraindanceDatabase
import dev.vladleesi.braindanceapp.persistence.DatabaseFiles
import dev.vladleesi.braindanceapp.persistence.KoinSessionSource
import dev.vladleesi.braindanceapp.persistence.SessionSource
import dev.vladleesi.braindanceapp.persistence.newTestDatabaseFiles
import dev.vladleesi.braindanceapp.persistence.open
import dev.vladleesi.braindanceapp.persistence.removeEverything
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.ui.account.AccountViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * A repository over a real database file and the fake backend, in virtual time. Queries run on the test's scheduler, so
 * nothing happens unless the test lets time pass with [settle] or [pass].
 *
 * With [journey] the session is the app's own: a real [SessionManager] over [tokenStore] that tells the repository when
 * it ends, the sign-in routes answered by [auth], and [log] holding every request of both fakes in the order they
 * arrived. [sessions] then plays no part, and [signInReal] and [accountViewModel] take the place of [signIn].
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class Harness(
    private val tests: TestScope,
    val files: DatabaseFiles = newTestDatabaseFiles(),
    val sessions: MutableStateFlow<AuthState> = MutableStateFlow(AuthState.Unknown),
    private val limits: RunLimits = RunLimits(),
    val journey: Boolean = false,
    val tokenStore: MemoryTokenStore = MemoryTokenStore(),
    /** What visit counting is told, as the registered one would be. */
    private val analytics: Analytics = noAnalytics,
) {
    val clock = TestClock(tests.testScheduler)
    val backend = FakeSyncBackend { clock.now().toEpochMilliseconds() }
    val dispatcher = StandardTestDispatcher(tests.testScheduler)
    var sessionsEnded = 0
        private set

    /** Every finished run, in order, as the repository was told about it. */
    val reports = mutableListOf<Pair<RunKind, RunReport>>()
    val auth = AuthFake()

    /** The device's network as the platform says it: usable on Wi-Fi until a test says otherwise. */
    val network = FakeNetworkSignal()

    /** Every request of the backend and of the sign-in routes, as `METHOD /path`, in the order they arrived. */
    val log = mutableListOf<String>()

    /** The session manager of the current start: a new process builds a new one over the same [tokenStore]. */
    lateinit var manager: SessionManager
        private set

    private val client =
        mockBackendClient(dispatcher, auth = { if (journey) tokens = { manager } }) { request ->
            log += "${request.method.value} ${request.url.encodedPath}"
            if (journey && AuthFake.owns(request.url.encodedPath)) {
                auth.handle(this, request)
            } else {
                backend.handle(this, request)
            }
        }

    /** The stored-session reads the repository made, and what the next one does: a way to make one fail. */
    var restores = 0
        private set
    var restoreFailure: Exception? = null

    /** Makes asking for the session's state fail, as when the graph that holds the session manager was closed. */
    var stateFailure: Exception? = null

    private val standInSession =
        object : SessionSource {
            override val state: StateFlow<AuthState>
                get() {
                    stateFailure?.let { throw it }
                    return sessions
                }

            override suspend fun restore() {
                restores += 1
                restoreFailure?.let { throw it }
            }

            override suspend fun endSessionOf(userId: String) {
                if ((sessions.value as? AuthState.SignedIn)?.userId != userId) return
                sessionsEnded += 1
                repository.sessionEnded()
                sessions.value = AuthState.SignedOut
            }
        }

    lateinit var repository: OfflineLibraryRepository
        private set

    init {
        start()
    }

    /** Starts a repository as when the app starts: the same files, a new process. */
    fun start() {
        if (journey) {
            // The manager tells the repository when the session ends, as the app's graph does, from inside its lock.
            manager =
                SessionManager(
                    remote = AuthRemote(client),
                    store = tokenStore,
                    clock = clock,
                    onEnded = { repository.sessionEnded() },
                    retryDelay = { RETRY_DELAY },
                    revokeScope = CoroutineScope(SupervisorJob() + dispatcher),
                )
        }
        repository =
            OfflineLibraryRepository(
                files = lazyOf(files),
                remote = lazyOf(LibraryRemote(client)),
                sessions = if (journey) KoinSessionSource(lazyOf(manager)) else standInSession,
                parentScope = tests.backgroundScope,
                network = lazyOf(network),
                clock = clock,
                random = Random(SEED),
                queryContext = dispatcher,
                limits = limits,
                runObserver = { kind, report -> reports += kind to report },
                analytics = analytics,
            )
    }

    /** The process ends: the database is closed, the files stay. */
    fun stop() {
        repository.close()
    }

    /** Signs in as the session manager does: the old account's data is dropped first, then the new state shows. */
    fun signIn(user: String = "user-a") {
        repository.sessionEnded()
        sessions.value = AuthState.SignedIn(user)
    }

    fun signOut() {
        repository.sessionEnded()
        sessions.value = AuthState.SignedOut
    }

    /** Signs in through the real session manager, as a finished sign-in does. */
    suspend fun signInReal(user: String = "user-a") {
        check(journey) { "Only a journey has a session manager" }
        manager.signedIn(TokenResponse("a1", ACCESS_SECONDS, "r1", "s1", user))
    }

    /**
     * The account page's view model over the real session and this repository as its outbox, which [outbox] may wrap,
     * for a test that watches the calls made on it.
     */
    fun accountViewModel(outbox: (LibraryOutbox) -> LibraryOutbox = { it }): AccountViewModel {
        check(journey) { "Only a journey has a session manager" }
        return AccountViewModel(
            AuthRepository(AuthRemote(client), manager, DeviceName { null }, analytics = noAnalytics),
            outbox = outbox(repository),
        )
    }

    /** Lets everything that is ready at this moment run. */
    fun settle() = tests.runCurrent()

    /** Lets [duration] of virtual time pass, running everything that becomes ready. */
    fun pass(duration: Duration) {
        tests.advanceTimeBy(duration)
        tests.runCurrent()
    }

    /** Opens the database directly, as a second reader of the file would. */
    suspend fun <T> inspect(block: suspend (BraindanceDatabase, LibraryStore, LibraryReads) -> T): T {
        val database = files.open(dispatcher)
        try {
            return block(database, LibraryStore(database, clock), LibraryReads(database))
        } finally {
            database.close()
        }
    }

    fun cleanUp() {
        stop()
        files.removeEverything()
    }

    private companion object {
        const val SEED = 7
        const val ACCESS_SECONDS = 900L
        val RETRY_DELAY = 500.milliseconds
    }
}
