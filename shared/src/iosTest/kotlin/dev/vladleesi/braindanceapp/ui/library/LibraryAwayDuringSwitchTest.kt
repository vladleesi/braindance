// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.ui.screens.LibraryListScreen
import dev.vladleesi.braindanceapp.ui.screens.LibraryParts
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryListViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryViewModel
import kotlin.test.Test
import kotlin.test.assertTrue

private const val PROBE_LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"

/**
 * The player is on another screen (Account, pushed over the tab) while one account signs out and another signs in:
 * what the first typed never comes back for the second, in the field or in a read (C3-15, K12, pitfall 11).
 */
@OptIn(ExperimentalTestApi::class)
class LibraryAwayDuringSwitchTest {
    private fun ComposeUiTest.has(text: String) =
        onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** View models that live outside the screen's composition, as a navigation entry's do. */
    private fun entryParts(fake: FakeLibraryRepository): LibraryParts {
        val sections = mutableMapOf<LibrarySection, LibraryViewModel>()
        val lists = mutableMapOf<String, LibraryListViewModel>()
        val picker = CollectionPickerViewModel(fake)
        return LibraryParts(
            section = { s -> sections.getOrPut(s) { LibraryViewModel(s, fake) } },
            list = { id -> lists.getOrPut(id) { LibraryListViewModel(id, fake) } },
            picker = { picker },
            repository = fake,
            sync = FakeLibrarySync(),
        )
    }

    // P1: the player is on Profile (pushed over the Library) while A signs out and B signs in. The Library entry keeps
    // its saved state but is not composed, so its sign-out effect never runs.
    @Test
    fun aSearchTypedByOneAccountDoesNotComeBackForTheNextWhenTheScreenWasAwayDuringTheSwitch() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
            val parts = entryParts(fake)
            var visible by mutableStateOf(true)
            with(ScreenHarness()) {
                show {
                    val holder = rememberSaveableStateHolder()
                    if (visible) holder.SaveableStateProvider("library") { LibraryScreen(Modifier, parts) }
                }
            }
            waitForIdle()
            onNode(hasContentDescription("Search this page")).performTextInput("annsecret")
            waitForIdle()
            visible = false
            waitForIdle()
            fake.endSession(AuthState.SignedOut)
            waitForIdle()
            fake.signIn("bob", summary(playing = 1))
            waitForIdle()
            visible = true
            waitForIdle()
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            runCatching { waitUntil(timeoutMillis = 3_000) { fake.shelfRequests.last().query != null } }
            val shownToB = has("annsecret")
            val last = fake.shelfRequests.last()
            assertTrue(
                !shownToB && last.query == null,
                "A's search shows for B: field=$shownToB, B's last read query=${last.query}",
            )
        }

    // P2: the same for the list page.
    @Test
    fun theListPageSearchOfOneAccountDoesNotComeBackForTheNext() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 1, lists = listOf(list(PROBE_LIST, "Co-op"))), emptyList())
            val parts = entryParts(fake)
            var visible by mutableStateOf(true)
            with(ScreenHarness().also { it.navigator.navigate(LibraryListRoute(PROBE_LIST)) }) {
                show {
                    val holder = rememberSaveableStateHolder()
                    if (visible) {
                        holder.SaveableStateProvider("list") {
                            LibraryListScreen(LibraryListRoute(PROBE_LIST), Modifier, parts)
                        }
                    }
                }
            }
            waitForIdle()
            onNode(hasContentDescription("Search this page")).performTextInput("annsecret")
            waitForIdle()
            visible = false
            waitForIdle()
            fake.endSession(AuthState.SignedOut)
            waitForIdle()
            fake.signIn("bob", summary(playing = 1, lists = listOf(list(PROBE_LIST, "Co-op"))))
            waitForIdle()
            visible = true
            waitForIdle()
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            runCatching { waitUntil(timeoutMillis = 3_000) { fake.listRequests.lastOrNull()?.query != null } }
            val shownToB = has("annsecret")
            val query = fake.listRequests.lastOrNull()?.query
            assertTrue(
                !shownToB && query == null,
                "A's list search for B: field=$shownToB, B's last list read query=$query",
            )
        }
}
