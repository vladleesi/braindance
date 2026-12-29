// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.koin

import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.AnalyticsGate
import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthRemote
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.DeviceName
import dev.vladleesi.braindanceapp.data.auth.MemoryTokenStore
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import dev.vladleesi.braindanceapp.data.auth.SessionManager
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.library.FlushResult
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryOutbox
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.data.library.LostChanges
import dev.vladleesi.braindanceapp.data.library.OfflineLibrary
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.persistence.library.LibraryGameHints
import dev.vladleesi.braindanceapp.persistence.library.LibrarySync
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.account.AccountViewModel
import dev.vladleesi.braindanceapp.ui.account.SignOutGate
import dev.vladleesi.braindanceapp.ui.library.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.library.GameLibraryState
import dev.vladleesi.braindanceapp.ui.library.GameLibraryViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryListViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryViewModel
import dev.vladleesi.braindanceapp.ui.library.PickerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.binds
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.time.Duration

class InitKoinTest {
    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun aSecondHostReusesTheRunningKoin() {
        // Stands in for the first host's start.
        val running = startKoin {}.koin

        initKoin(endpoints = AppEndpoints("https://api.test", "https://app.test", "", staging = true))

        assertSame(running, KoinPlatform.getKoin())
    }

    @Test
    fun theRealGraphHoldsOneLibraryUnderEveryNameItAnswersTo() {
        initKoin(endpoints = AppEndpoints("https://api.test", "https://app.test", "", staging = true))
        val koin = KoinPlatform.getKoin()

        val repository = koin.get<LibraryRepository>()

        assertSame<Any>(repository, koin.get<OfflineLibrary>(), "the list edits are the repository")
        assertSame<Any>(repository, koin.get<LibraryOutbox>(), "the outbox is the repository")
        assertSame<Any>(repository, koin.get<LibrarySync>(), "the sync triggers are the repository")
        assertSame<Any>(repository, koin.get<LibraryGameHints>(), "the hints are the repository")
        assertEquals(
            1,
            koin.getAll<SessionEndListener>().count { it === repository },
            "it hears of a session ending once, so the wipe is not done twice",
        )
    }

    @Test
    fun thePhonesHaveOneGateAndNothingOpensIt() {
        initKoin(endpoints = AppEndpoints("https://api.test", "https://app.test", "", staging = true))
        val koin = KoinPlatform.getKoin()

        val gate = koin.get<AnalyticsGate>()

        // PhoneCountingTest shows what the reporters do with it, closed and open.
        assertSame<Any>(gate, koin.get<Analytics>(), "what reports and what opens hold the same gate")
        assertFalse(gate.isOpen, "the phones send nothing yet")
    }

    @Test
    fun stoppingKoinReleasesTheLibraryAndStartingAgainMakesANewOne() {
        val endpoints = AppEndpoints("https://api.test", "https://app.test", "", staging = true)
        initKoin(endpoints = endpoints)
        val first = KoinPlatform.getKoin().get<LibraryRepository>()

        stopKoin()
        initKoin(endpoints = endpoints)

        assertNotSame(first, KoinPlatform.getKoin().get<LibraryRepository>())
    }

    /**
     * The library, by every name the graph answers to, with the outbox's flush and pending count replaced by ones a
     * test reads. It stands in for the library single, so the account page's view model gets this one only if it asks
     * the graph for its outbox, and not if it builds its own.
     */
    private class SpyLibrary(
        private val real: LibraryRepository,
    ) : LibraryRepository by real,
        SessionEndListener by (real as SessionEndListener),
        LibraryOutbox,
        LibrarySync by (real as LibrarySync),
        LibraryGameHints by (real as LibraryGameHints) {
        var flushes = 0
        override val pending: StateFlow<Int> = MutableStateFlow(2)
        override val lost: StateFlow<LostChanges> = MutableStateFlow(LostChanges.None)

        override suspend fun flush(timeout: Duration): FlushResult {
            flushes += 1
            return FlushResult.NotSaved(2, LibraryFailure.Network)
        }

        override fun forgetPendingOnSessionEnd() = Unit

        override fun keepCountingPending() = Unit

        override fun acknowledgeLost() = Unit
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun accountViewModelGetsTheStoreOutbox() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                initKoin(endpoints = AppEndpoints("https://api.test", "https://app.test", "", staging = true))
                val koin = KoinPlatform.getKoin()
                val library = koin.get<LibraryRepository>()
                assertEquals(1, koin.getAll<LibraryOutbox>().distinct().size, "one outbox in the graph")
                assertSame<Any>(library, koin.getAll<LibraryOutbox>().single(), "the library's own")
                assertEquals(1, koin.getAll<SessionEndListener>().count { it === library })
                val spy = SpyLibrary(library)
                // The platform's own session storage needs a host this test does not have, so the sign-in pieces are
                // the same classes over an engine that answers nothing.
                val silent = mockBackendClient(StandardTestDispatcher(testScheduler)) { respondJson("{}") }
                val remote = AuthRemote(silent)
                val auth =
                    AuthRepository(
                        remote,
                        SessionManager(remote, MemoryTokenStore()),
                        DeviceName { null },
                        analytics = noAnalytics,
                    )
                koin.loadModules(
                    listOf(
                        module {
                            single { auth }
                            single { spy } binds
                                arrayOf(
                                    LibraryRepository::class,
                                    SessionEndListener::class,
                                    LibraryOutbox::class,
                                    LibrarySync::class,
                                    LibraryGameHints::class,
                                )
                        },
                    ),
                    allowOverride = true,
                )

                val viewModel = koin.get<AccountViewModel>()
                viewModel.signOut()
                testScheduler.advanceUntilIdle()

                assertEquals(1, spy.flushes, "the page asked the library's outbox to send before signing out")
                assertEquals(
                    SignOutGate.NotSaved(2, LibraryFailure.Network, everywhere = false),
                    viewModel.state.value.signOutGate,
                )
            } finally {
                Dispatchers.resetMain()
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theLibraryViewModelsResolveFromTheRealGraph() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                initKoin(endpoints = AppEndpoints("https://api.test", "https://app.test", "", staging = true))
                val koin = KoinPlatform.getKoin()
                // The platform's own session storage needs a host this test does not have, so the library is a
                // fake. What is under test is that the graph builds each view model with the parameter it is given.
                koin.loadModules(
                    listOf(module { single<LibraryRepository> { FakeLibraryRepository() } }),
                    allowOverride = true,
                )
                val ids = MutableStateFlow(7L)

                val section = koin.get<LibraryViewModel> { parametersOf(LibrarySection.Playing) }
                val list = koin.get<LibraryListViewModel> { parametersOf("4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b") }
                val picker = koin.get<CollectionPickerViewModel>()
                val game = koin.get<GameLibraryViewModel> { parametersOf(ids as StateFlow<Long>) }

                assertEquals(LibrarySection.Playing, section.section)
                assertEquals("4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b", list.listId)
                assertEquals(PickerState.Closed, picker.state.value)
                assertEquals(GameLibraryState.Unknown, game.state.value)
                testScheduler.advanceUntilIdle()
            } finally {
                Dispatchers.resetMain()
            }
        }
}
