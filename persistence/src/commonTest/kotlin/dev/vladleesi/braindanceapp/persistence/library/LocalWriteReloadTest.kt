// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.ui.library.LibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A game the player adds from another screen with no connection is stored on the device only. The Library page that
 * was showing before must read it when the player comes back, not wait for a server answer that cannot come.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocalWriteReloadTest {
    @Test
    fun aGameAddedOfflineFromAnotherScreenShowsWhenTheLibraryIsShownAgain() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val harness = Harness(this)
            try {
                harness.signInAndSync()
                harness.goOffline()
                val library = LibraryViewModel(LibrarySection.All, harness.repository)
                library.load()
                harness.settle()
                library.revalidate()
                harness.settle()
                assertEquals(
                    0,
                    library.state.value.pager
                        ?.items
                        ?.size,
                )

                harness.repository.readGame(5)
                harness.repository.setStatus(5, LibraryStatus.Playing)
                harness.settle()
                library.revalidate()
                harness.settle()

                assertEquals(
                    listOf(5L),
                    library.state.value.pager
                        ?.items
                        ?.map { it.gameId },
                )
            } finally {
                harness.cleanUp()
                Dispatchers.resetMain()
            }
        }

    @Test
    fun aLocalWriteMovesTheRevisionAndAReadOnlyVisitDoesNot() =
        harnessTest { harness ->
            harness.signInAndSync()
            harness.goOffline()
            val start = harness.repository.memory.value.revision

            harness.repository.readGame(5)
            harness.settle()
            assertEquals(start, harness.repository.memory.value.revision, "reading a game changes nothing")

            harness.repository.setStatus(5, LibraryStatus.Playing)
            harness.settle()
            val written = harness.repository.memory.value.revision
            assertTrue(written > start, "a stored write is a change a page must read again")

            harness.repository.removeFromCollection(5)
            harness.settle()
            assertTrue(harness.repository.memory.value.revision > written, "so is every later one")
        }
}
