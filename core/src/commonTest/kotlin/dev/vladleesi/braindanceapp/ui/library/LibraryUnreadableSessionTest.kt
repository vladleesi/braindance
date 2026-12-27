// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"

/**
 * A stored session that cannot be read leaves the account unknown. The library pages say that, with a way to try
 * again, and never stay on their loading state for it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryUnreadableSessionTest : ViewModelTest() {
    private val repository = FakeLibraryRepository(initialAccount = AuthState.Unknown)

    @Test
    fun aLibrarySectionSaysItsSessionCannotBeReadAndRetryAsksAgain() =
        runTest(dispatcher) {
            val library = LibraryViewModel(LibrarySection.All, repository)
            library.load()
            advanceUntilIdle()
            assertEquals(LibraryAccount.Unknown, library.state.value.account, "not known yet is not unreadable")

            repository.setUnreadable(true)
            advanceUntilIdle()
            assertEquals(LibraryAccount.Unreadable, library.state.value.account)

            library.retry()
            assertEquals(listOf("retryAccount"), repository.calls.filter { it == "retryAccount" })
        }

    @Test
    fun aListPageSaysTheSameAndRetryAsksAgain() =
        runTest(dispatcher) {
            val page = LibraryListViewModel(LIST_ID, repository)
            page.load()
            repository.setUnreadable(true)
            advanceUntilIdle()
            assertEquals(LibraryAccount.Unreadable, page.state.value.account)

            page.retry()
            assertEquals(listOf("retryAccount"), repository.calls.filter { it == "retryAccount" })
        }

    @Test
    fun aRetryWhileTheSessionIsFineReadsNothingAgain() =
        runTest(dispatcher) {
            repository.signIn("ann")
            val library = LibraryViewModel(LibrarySection.All, repository)
            library.load()
            advanceUntilIdle()

            library.retry()

            assertEquals(emptyList(), repository.calls.filter { it == "retryAccount" })
        }

    @Test
    fun aSessionThatBecomesReadableShowsTheSignedInAccount() =
        runTest(dispatcher) {
            val library = LibraryViewModel(LibrarySection.All, repository)
            library.load()
            repository.setUnreadable(true)
            advanceUntilIdle()

            repository.setUnreadable(false)
            repository.signIn("ann")
            advanceUntilIdle()

            assertEquals(LibraryAccount.SignedIn, library.state.value.account)
        }
}
