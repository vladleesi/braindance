// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.Lifecycle
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.persistence.library.SyncStatus
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import kotlin.test.Test
import kotlin.test.assertEquals

/** When the Library reads again (C3-8, K9): once to load, then once for each time it is shown or a sync ends on top. */
@OptIn(ExperimentalTestApi::class)
class LibraryRevalidateTest {
    private val entries = (1L..40L).map { game(it, "Game $it") }

    private fun reads(
        fake: FakeLibraryRepository,
        call: String,
    ) = fake.calls.count { it == call }

    @Test
    fun theFirstShowReadsTheOverviewAndTheShelfOnce() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 40), entries)
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()

            assertEquals(1, reads(fake, "refreshSummary"))
            assertEquals(1, reads(fake, "shelf"))
        }

    @Test
    fun comingBackToTheScreenChecksOnceInTheBackground() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 40), entries)
            val harness = ScreenHarness()
            with(harness) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()

            harness.lifecycle.currentState = Lifecycle.State.STARTED
            waitForIdle()
            harness.lifecycle.currentState = Lifecycle.State.RESUMED
            waitForIdle()

            assertEquals(2, reads(fake, "refreshSummary"), "one background check")
            assertEquals(1, reads(fake, "shelf"), "nothing changed, so the page is not read again")
        }

    @Test
    fun aSyncThatEndsWhileTheTopIsShownChecksOnceAndOneScrolledAwayDoesNot() =
        runComposeUiTest {
            val sync = FakeLibrarySync()
            val fake = fakeLibrary(summary(playing = 40), entries)
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake, sync)) } }
            waitForIdle()
            val before = reads(fake, "refreshSummary")

            sync.mutableStatus.value = SyncStatus.Syncing
            waitForIdle()
            sync.mutableStatus.value = SyncStatus.Idle
            waitForIdle()
            assertEquals(before + 1, reads(fake, "refreshSummary"), "at the top: one check")

            onNode(hasScrollToIndexAction()).performScrollToIndex(30)
            waitForIdle()
            sync.mutableStatus.value = SyncStatus.Syncing
            waitForIdle()
            sync.mutableStatus.value = SyncStatus.Idle
            waitForIdle()
            assertEquals(before + 1, reads(fake, "refreshSummary"), "scrolled away: none")
        }
}
