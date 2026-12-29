// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.AnalyticsGate
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.auth.StoredSession
import dev.vladleesi.braindanceapp.data.auth.TokenStore
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.persistence.library.NetworkSignal
import dev.vladleesi.braindanceapp.persistence.library.OfflineLibraryRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.bind
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Building the library's part of the Koin graph does no work at all: no HTTP client, no session manager, and no
 * database location. Those are resolved by the repository's own start coroutine, on the context it was given, which
 * is never the thread that starts Koin (decision M4).
 */
class StartupWorkTest {
    private class Counts {
        var clients = 0
        var managers = 0
        var files = 0
        var signals = 0
        var reads = 0
        var failReads = false
    }

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    private fun TestScope.startGraph(counts: Counts): OfflineLibraryRepository {
        val store =
            object : TokenStore {
                override suspend fun read(): StoredSession? {
                    counts.reads += 1
                    if (counts.failReads) error("The keychain is locked")
                    return null
                }

                override suspend fun write(session: StoredSession) = Unit

                override suspend fun clear() = Unit
            }
        val graph =
            module {
                single<HttpClient> {
                    counts.clients += 1
                    HttpClient(MockEngine { respond("") })
                }
                single {
                    counts.managers += 1
                    SessionManager(AuthRemote(get()), store)
                }
                single { AnalyticsGate() } bind Analytics::class
            }
        val koin =
            startKoin {
                modules(
                    graph,
                    persistenceModule(
                        StandardTestDispatcher(testScheduler),
                        files = {
                            counts.files += 1
                            newTestDatabaseFiles()
                        },
                        network = {
                            counts.signals += 1
                            NetworkSignal { emptyFlow() }
                        },
                    ),
                )
            }.koin
        return koin.get<LibraryRepository>() as OfflineLibraryRepository
    }

    @Test
    fun startingTheGraphResolvesNothingAndTheStartCoroutineDoesTheWork() =
        runTest {
            val counts = Counts()

            val repository = startGraph(counts)

            assertEquals(
                listOf(0, 0, 0, 0, 0),
                listOf(counts.clients, counts.managers, counts.files, counts.reads, counts.signals),
            )

            advanceUntilIdle()

            assertEquals(1, counts.managers, "the session manager is resolved by the start coroutine")
            assertEquals(1, counts.reads, "and the stored session is read once")
            assertEquals(1, counts.clients, "the manager's own client is the only one: the library's was not asked for")
            assertEquals(1, counts.files, "nobody is signed in, so a database left behind is looked for")
            assertEquals(0, counts.signals, "the network is not watched before the app comes to the front")
            assertTrue(!repository.closed)

            repository.foreground()
            advanceUntilIdle()

            assertEquals(1, counts.signals, "it is built when the first screen shows")
            repository.background()
            repository.foreground()
            advanceUntilIdle()
            assertEquals(1, counts.signals, "and only once")
        }

    @Test
    fun aStoredSessionThatCannotBeReadIsLoggedAndTriedAgainWhenTheAppComesBack() =
        runTest {
            val counts = Counts().apply { failReads = true }
            val repository = startGraph(counts)

            advanceUntilIdle()
            assertEquals(1, counts.reads, "the first read failed and was caught")
            assertTrue(!repository.closed, "and the repository went on")

            counts.failReads = false
            repository.foreground()
            advanceUntilIdle()

            assertEquals(2, counts.reads, "coming back to the front reads the stored session again")
            assertEquals(1, counts.files, "and the signed-out start looked for leftovers once it knew")
        }

    @Test
    fun stoppingKoinClosesTheRepository() =
        runTest {
            val repository = startGraph(Counts())
            advanceUntilIdle()

            stopKoin()

            assertTrue(repository.closed)
        }
}
