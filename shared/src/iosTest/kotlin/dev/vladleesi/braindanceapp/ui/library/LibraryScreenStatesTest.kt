// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.LibraryReadFailure
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.persistence.library.SyncStatus
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The block's own top padding is 16 dp more than its bottom padding, and the grid pads its bottom: 24 dp is room. */
private const val BLOCK_CENTRE_TOLERANCE = 24

/** Every state of the Library tab shows its own words (C3-6, LS1 to LS8). */
@OptIn(ExperimentalTestApi::class)
class LibraryScreenStatesTest {
    private fun androidx.compose.ui.test.ComposeUiTest.count(text: String) =
        onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size

    @Test
    fun aGuestSeesTheGuestBlockAndItsButtonsGoToSignInAndDiscover() =
        runComposeUiTest {
            val fake = fakeLibrary().also { it.endSession() }
            val harness = ScreenHarness()
            with(harness) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()

            onNodeWithText("Sign in to start your library").assertIsDisplayed()
            assertEquals(0, count("New list"), "a guest has no New list")
            assertEquals(emptyList(), fake.calls.filter { it.startsWith("shelf") || it == "refreshSummary" })

            onNodeWithText("Sign in").performClick()
            assertEquals(SignInRoute, harness.stack().last())
            onNodeWithText("Discover games").performClick()
            assertEquals(BottomBarRoute.DiscoverRoute, harness.navigator.state.topLevelRoute)
        }

    @Test
    fun aFirstFailureShowsOneMessageAndTryAgainRefreshesTheSyncThenTheScreen() =
        runComposeUiTest {
            val fake = fakeLibrary(summary = null)
            // One log for both, so the order of the two calls is visible.
            val sync = FakeLibrarySync(fake.calls)
            fake.shelfPage = { LibraryRead.Failed(LibraryReadFailure.Network) }
            fake.summaryRead = LibraryRead.Failed(LibraryReadFailure.Network)
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake, sync)) } }
            waitForIdle()

            onNodeWithText("Your library could not be loaded.").assertIsDisplayed()
            assertEquals(1, count("Your library could not be"), "one failure message, never two")

            val before = fake.calls.size
            onNodeWithText("Try again").performClick()
            waitForIdle()
            assertEquals(1, sync.refreshes)
            val after = fake.calls.drop(before)
            assertTrue(after.indexOf("refreshNow") in 0 until after.indexOf("refreshSummary"), "the sync first: $after")
        }

    @Test
    fun anEmptyStatusSectionSaysSo() =
        runComposeUiTest {
            val fake = fakeLibrary(summary = summary(playing = 1, completed = 0), entries = emptyList())
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()
            onNodeWithContentDescription("Completed, 0").performClick()
            waitForIdle()
            onNodeWithText("No games marked Completed yet.").assertIsDisplayed()
        }

    @Test
    fun everythingEmptyShowsTheEmptyLibraryWithoutAToolbar() =
        runComposeUiTest {
            val fake = fakeLibrary(summary = summary())
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()
            onNodeWithText("Your library is empty").assertIsDisplayed()
            assertEquals(0, count("Search this page"))
            assertEquals(0, count("All games"), "an empty collection shows the tabs and no chips of zeros")
            assertEquals(0, count("Playing"))
        }

    /**
     * Where the block stands in the room under [roomTop]: the gap above its icon tile and the gap below its last button
     * to the window's bottom. A block stood in the middle of that room has the two alike, within its own padding, and
     * one at the top has nothing above it and all of the room below.
     */
    private fun androidx.compose.ui.test.ComposeUiTest.assertCentredUnder(
        roomTop: Float,
        title: String,
        lastButton: String,
    ) {
        val window = onRoot().fetchSemanticsNode().boundsInRoot
        val first = onNodeWithText(title).fetchSemanticsNode().boundsInRoot
        val last = onNodeWithText(lastButton).fetchSemanticsNode().boundsInRoot
        // The tile is 56 dp with 12 dp under it, above the title.
        val tile = with(density) { 68.dp.toPx() }
        val tolerance = with(density) { BLOCK_CENTRE_TOLERANCE.dp.toPx() }
        val above = first.top - tile - roomTop
        val below = window.bottom - last.bottom
        assertTrue(
            abs(above - below) <= tolerance,
            "the gap above is $above and below is $below (window $window, room from $roomTop, " +
                "block ${first.top - tile} to ${last.bottom})",
        )
    }

    @Test
    fun aGuestBlockStandsInTheMiddleOfTheFreeSpaceNotNearTheTop() =
        runComposeUiTest {
            val fake = fakeLibrary().also { it.endSession() }
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()
            // The title bar is the one thing above the block.
            val barBottom = onNodeWithContentDescription("Profile").fetchSemanticsNode().boundsInRoot.bottom
            assertCentredUnder(barBottom, title = "Sign in to start your library", lastButton = "Discover games")
        }

    @Test
    fun theEmptyLibraryBlockStandsInTheMiddleOfTheFreeSpaceUnderTheTabs() =
        runComposeUiTest {
            val fake = fakeLibrary(summary = summary())
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()
            val tabsBottom =
                onNodeWithContentDescription("Collection, 0").fetchSemanticsNode().boundsInRoot.bottom
            assertCentredUnder(tabsBottom, title = "Your library is empty", lastButton = "Discover games")
        }

    @Test
    fun aSessionThatCannotBeReadSaysSoAndTryAgainReadsItAgain() =
        runComposeUiTest {
            val fake = FakeLibraryRepositoryUnknown.build()
            fake.setUnreadable(true)
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()

            onNodeWithText("Your sign-in could not be read on this device.").assertIsDisplayed()
            assertEquals(0, count("Loading"), "not a loading state that never ends")

            onNodeWithText("Try again").performClick()
            waitForIdle()
            assertEquals(1, fake.calls.count { it == "retryAccount" })
        }

    @Test
    fun theOfflineBannerCountsPendingChangesWithItsPlural() =
        runComposeUiTest {
            val sync = FakeLibrarySync()
            val fake = fakeLibrary(entries = listOf(game(1, "Zelda")))
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake, sync)) } }
            waitForIdle()

            sync.mutableStatus.value = SyncStatus.Offline(pending = 1)
            waitForIdle()
            onNodeWithText("You're offline. 1 change will sync when you're back online.").assertIsDisplayed()

            sync.mutableStatus.value = SyncStatus.Offline(pending = 3)
            waitForIdle()
            onNodeWithText("You're offline. 3 changes will sync when you're back online.").assertIsDisplayed()

            sync.mutableStatus.value = SyncStatus.Syncing
            waitForIdle()
            onNodeWithText("You're offline. 3 changes will sync when you're back online.").assertIsDisplayed()

            sync.mutableStatus.value = SyncStatus.Offline(pending = 0)
            waitForIdle()
            onNodeWithText("You're offline. Showing your library as last synced.").assertIsDisplayed()

            sync.mutableStatus.value =
                SyncStatus.Failed(dev.vladleesi.braindanceapp.data.repository.LibraryFailure.Other, 0)
            waitForIdle()
            onNodeWithText("Your library could not be refreshed. What you see may be out of date.").assertIsDisplayed()

            sync.mutableStatus.value = SyncStatus.Idle
            waitForIdle()
            assertEquals(0, count("You're offline"))
        }

    @Test
    fun theBannerNeverAppearsBesideTheFirstFailureMessage() =
        runComposeUiTest {
            val sync = FakeLibrarySync()
            sync.mutableStatus.value =
                SyncStatus.Failed(dev.vladleesi.braindanceapp.data.repository.LibraryFailure.Network, 0)
            val fake = fakeLibrary(summary = null)
            fake.summaryRead = LibraryRead.Failed(LibraryReadFailure.Network)
            fake.shelfPage = { LibraryRead.Failed(LibraryReadFailure.Network) }
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake, sync)) } }
            waitForIdle()
            assertEquals(1, count("could not be"), "only the first failure message, no banner")
        }

    @Test
    fun theSessionUnknownShowsNoTabs() =
        runComposeUiTest {
            val fake = FakeLibraryRepositoryUnknown.build()
            with(ScreenHarness()) { show { LibraryScreen(Modifier, libraryParts(fake)) } }
            waitForIdle()
            assertEquals(0, count("Collection"))
            assertEquals(0, count("New list"))
        }
}

private object FakeLibraryRepositoryUnknown {
    fun build() =
        dev.vladleesi.braindanceapp.data.repository
            .FakeLibraryRepository(AuthState.Unknown)
}
