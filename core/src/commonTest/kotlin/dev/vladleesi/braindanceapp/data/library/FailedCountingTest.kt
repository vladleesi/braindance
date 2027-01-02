// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.analytics.failingAnalytics
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The web's library while the counting service fails on every event: each change is saved and shown all the same. */
@OptIn(ExperimentalCoroutinesApi::class)
class FailedCountingTest : ViewModelTest() {
    @Test
    fun aGameAndAPublicListAreSavedWhenCountingFails() =
        runTest(dispatcher) {
            val backend = FakeLibraryBackend(dispatcher)
            val scope = CoroutineScope(dispatcher + SupervisorJob())
            val repository =
                RemoteLibraryRepository(
                    remote = backend.remote,
                    sessions = MutableStateFlow<AuthState>(AuthState.SignedIn("ann")),
                    endSession = {},
                    scope = scope,
                    analytics = failingAnalytics(),
                )
            repository.readGame(GAME)

            repository.setStatus(GAME, LibraryStatus.Playing)
            advanceUntilIdle()
            val listId = repository.createList("Co-op", null)
            advanceUntilIdle()
            val outcomes = mutableListOf<ListSave>()
            val shown = ListHeader(listId, "Co-op", null, 0, false)
            repository.saveList(listId, shown, ListDraft(isPublic = true)) { outcomes += it }
            advanceUntilIdle()

            assertEquals("playing", backend.statuses[GAME])
            assertEquals("true", backend.lists.getValue(listId)["public"])
            assertEquals(listOf<ListSave>(ListSave.Saved), outcomes, "the form hears that the list is saved")
            assertEquals(
                null,
                repository.notice.value?.content as? LibraryNoticeContent.Failed,
                "nothing says it failed",
            )
            repository.close()
            scope.cancel()
        }

    private companion object {
        const val GAME = 7L
    }
}
