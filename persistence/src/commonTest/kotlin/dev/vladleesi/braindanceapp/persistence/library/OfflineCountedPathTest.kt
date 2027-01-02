// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.analytics.CountedPath
import dev.vladleesi.braindanceapp.analytics.RecordingAnalytics
import dev.vladleesi.braindanceapp.analytics.countedScenarios
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test

/**
 * The phones' path through the table of counted scenarios: the offline library, which counts from its sync once the
 * server confirmed a change and the device committed the answer. The web's library is held to the same table in
 * `OnlineCountedPathTest`, so neither can drift from what `docs/analytics.md` says.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OfflineCountedPathTest {
    @Test
    fun everyScenarioOfTheTableGivesItsEvents() =
        runTest {
            for (scenario in countedScenarios) {
                val analytics = RecordingAnalytics()
                val harness = Harness(this, analytics = analytics)
                Dispatchers.setMain(harness.dispatcher)
                val path =
                    object : CountedPath(harness.dispatcher, analytics) {
                        private var list: String? = null

                        override suspend fun addToLibrary(status: LibraryStatus) {
                            harness.repository.readGame(GAME)
                            harness.repository.setStatus(GAME, status)
                        }

                        override suspend fun moveTo(status: LibraryStatus) = harness.repository.setStatus(GAME, status)

                        override suspend fun removeFromLibrary() {
                            val standing =
                                harness.repository.memory.value.games[GAME]
                                    ?.standing
                            if (standing ==
                                GameStanding.OnWishlist
                            ) {
                                harness.repository.removeFromWishlist(GAME)
                            } else {
                                harness.repository.removeFromCollection(GAME)
                            }
                        }

                        override suspend fun undoLast() =
                            harness.repository.undo(checkNotNull(harness.repository.notice.value).id)

                        override suspend fun createList() {
                            list = harness.repository.createList("Co-op", null)
                        }

                        override suspend fun makeListPublic() =
                            harness.repository.setListPublic(checkNotNull(list), true)

                        override fun letAnswersArrive() = harness.pass(LONG_WAIT / 10)
                    }
                try {
                    harness.signInAndSync()
                    path.run(scenario)
                } finally {
                    Dispatchers.resetMain()
                    harness.cleanUp()
                }
            }
        }

    private companion object {
        const val GAME = 7L
    }
}
