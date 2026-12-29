// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.AnalyticsGate
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.StoredSession
import dev.vladleesi.braindanceapp.data.library.GameRecord
import dev.vladleesi.braindanceapp.data.library.LibraryRead
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.persistence.library.FakeSyncBackend
import dev.vladleesi.braindanceapp.persistence.library.NetworkSignal
import dev.vladleesi.braindanceapp.persistence.library.OfflineLibraryRepository
import dev.vladleesi.braindanceapp.persistence.library.SlowTokenStore
import dev.vladleesi.braindanceapp.persistence.library.SyncStatus
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.bind
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The library the phones' graph builds counts through the graph's own gate, also when the gate is opened after the
 * library was built, as it is once the player agrees. It runs in real time on the same threads the apps use, over the
 * sync's fake backend. The stored session comes late, as a slow Keystore gives it, so the test presses only once the
 * account is known, and it leaves the graph only after the sync that reported has ended, since closing the graph closes
 * the database under any query that is still running.
 */
class AnalyticsWiringTest {
    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun anAddIsReportedThroughTheGraphsGateOpenedAfterTheLibraryWasBuilt() =
        runTest(timeout = TEST_TIMEOUT) {
            val reported = MutableStateFlow(emptyList<Pair<String, Map<String, String>>>())
            val backend = FakeSyncBackend { Clock.System.now().toEpochMilliseconds() }
            val store =
                SlowTokenStore().apply {
                    readDelay = SLOW_KEYSTORE
                    session = StoredSession("user-a", "refresh", "access", Clock.System.now().epochSeconds + HOUR)
                }
            val graph =
                module {
                    single<HttpClient> { mockBackendClient(Dispatchers.Default) { backend.handle(this, it) } }
                    single { SessionManager(AuthRemote(get()), store) }
                    single { AnalyticsGate() } bind Analytics::class
                }
            val koin =
                startKoin {
                    modules(
                        graph,
                        persistenceModule(
                            Dispatchers.Default,
                            { newTestDatabaseFiles() },
                            { NetworkSignal { emptyFlow() } },
                        ),
                    )
                }.koin
            val repository = koin.get<LibraryRepository>() as OfflineLibraryRepository
            koin.get<AnalyticsGate>().open { event -> reported.update { it + (event.name to event.parameters) } }

            withContext(Dispatchers.Default) {
                withTimeout(WAIT) {
                    koin.get<SessionManager>().state.first { it is AuthState.SignedIn }
                    repository.foreground()
                    assertIs<LibraryRead.Value<GameRecord>>(repository.readGame(GAME), "the read is answered")
                    assertEquals(emptyList(), reported.value, "a read is not counted")
                    repository.setStatus(GAME, LibraryStatus.Playing)
                    reported.first { it.isNotEmpty() }
                    repository.pending.first { it == 0 }
                    repository.status.first { it == SyncStatus.Idle }
                    // Idle and no pending change are published before the run's last database work. A read queues
                    // behind that work, so the graph closes only once it is done.
                    repository.readGame(GAME)
                }
            }

            assertEquals(listOf("library_add" to mapOf("status" to "playing")), reported.value)
        }

    private companion object {
        const val GAME = 5L
        const val HOUR = 3_600L
        val SLOW_KEYSTORE = 300.milliseconds
        val WAIT = 30.seconds
        val TEST_TIMEOUT = 2.minutes
    }
}
