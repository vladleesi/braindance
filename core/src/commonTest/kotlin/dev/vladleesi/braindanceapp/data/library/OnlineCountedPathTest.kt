// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.analytics.CountedPath
import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.analytics.countedScenarios
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.TestTimeSource

/**
 * The web's path through the table of counted scenarios: its in-memory library, which counts from the server's answer
 * to a press. The phones' offline library is held to the same table in `OfflineCountedPathTest`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OnlineCountedPathTest : ViewModelTest() {
    @Test
    fun everyScenarioOfTheTableGivesItsEvents() =
        runTest(dispatcher) {
            for (scenario in countedScenarios) {
                val analytics = RecordingAnalytics()
                val scope = CoroutineScope(dispatcher + SupervisorJob())
                val repository =
                    RemoteLibraryRepository(
                        remote = FakeLibraryBackend(dispatcher).remote,
                        sessions = MutableStateFlow<AuthState>(AuthState.SignedIn("ann")),
                        endSession = {},
                        scope = scope,
                        timeSource = TestTimeSource(),
                        analytics = analytics,
                    )
                val path =
                    object : CountedPath(dispatcher, analytics) {
                        private var list: String? = null

                        override suspend fun addToLibrary(status: LibraryStatus) {
                            repository.readGame(GAME)
                            repository.setStatus(GAME, status)
                        }

                        override suspend fun moveTo(status: LibraryStatus) = repository.setStatus(GAME, status)

                        override suspend fun removeFromLibrary() {
                            val standing =
                                repository.memory.value.games[GAME]
                                    ?.standing
                            if (standing ==
                                GameStanding.OnWishlist
                            ) {
                                repository.removeFromWishlist(GAME)
                            } else {
                                repository.removeFromCollection(GAME)
                            }
                        }

                        override suspend fun undoLast() = repository.undo(checkNotNull(repository.notice.value).id)

                        override suspend fun createList() {
                            list = repository.createList("Co-op", null)
                        }

                        override suspend fun makeListPublic() {
                            val id = checkNotNull(list)
                            val shown = ListHeader(id, "Co-op", null, 0, false)
                            repository.saveList(id, shown, ListDraft(isPublic = true)) {}
                        }

                        override fun letAnswersArrive() = testScheduler.advanceUntilIdle()
                    }
                try {
                    path.run(scenario)
                } finally {
                    repository.close()
                    scope.coroutineContext[Job]?.cancel()
                }
            }
        }

    private companion object {
        const val GAME = 7L
    }
}
