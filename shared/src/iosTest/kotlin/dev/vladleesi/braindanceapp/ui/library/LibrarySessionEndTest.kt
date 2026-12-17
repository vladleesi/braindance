// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.compose.LocalSavedStateRegistryOwner
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.Route
import dev.vladleesi.braindanceapp.navigation.toEntries
import dev.vladleesi.braindanceapp.ui.components.library.ForgetLibraryScreensOnSignOut
import dev.vladleesi.braindanceapp.ui.screens.LibraryParts
import dev.vladleesi.braindanceapp.ui.screens.LibraryScreen
import dev.vladleesi.braindanceapp.ui.viewmodels.CollectionPickerViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryListViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryViewModel
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The Library is away (Account is pushed over it) when the session ends. It cannot clear itself then, so the app's
 * navigation drops what it saved: for the next account and for the same account signing in again, in memory and in
 * what is written out with the next save (C3-15, K12, pitfall 11). The real navigation entries and their holders are
 * used.
 */
@OptIn(ExperimentalTestApi::class)
class LibrarySessionEndTest {
    private class Host :
        LifecycleOwner,
        ViewModelStoreOwner,
        SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore = ViewModelStore()
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

        init {
            savedState.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }
    }

    /** Whether [needle] is anywhere inside a saved value, however deep: maps, lists, and the text itself. */
    private fun holds(
        saved: Any?,
        needle: String,
    ): Boolean =
        when (saved) {
            is String -> needle in saved
            is Map<*, *> -> saved.entries.any { holds(it.key, needle) || holds(it.value, needle) }
            is Iterable<*> -> saved.any { holds(it, needle) }
            null -> false
            else -> needle in saved.toString()
        }

    private fun ComposeUiTest.has(text: String) =
        onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** View models that outlive the screen, as a navigation entry's do. */
    private fun entryParts(fake: FakeLibraryRepository): LibraryParts {
        val sections = mutableMapOf<LibrarySection, LibraryViewModel>()
        val picker = CollectionPickerViewModel(fake)
        return LibraryParts(
            section = { s -> sections.getOrPut(s) { LibraryViewModel(s, fake) } },
            list = { id -> LibraryListViewModel(id, fake) },
            picker = { picker },
            repository = fake,
            sync = FakeLibrarySync(),
        )
    }

    private fun ComposeUiTest.show(
        harness: ScreenHarness,
        registry: SaveableStateRegistry,
        fake: FakeLibraryRepository,
        parts: LibraryParts,
        withOwner: Boolean = true,
    ) {
        with(harness) {
            show {
                val host = remember { Host() }
                CompositionLocalProvider(
                    LocalSaveableStateRegistry provides registry,
                    LocalViewModelStoreOwner provides host,
                    LocalSavedStateRegistryOwner provides host,
                    LocalLifecycleOwner provides host,
                    LocalDensity provides Density(1f),
                    LocalNavigator provides navigator,
                ) {
                    if (withOwner) ForgetLibraryScreensOnSignOut(fake.account, navigator.state)
                    NavDisplay(
                        entries =
                            navigator.state.toEntries { key ->
                                NavEntry(key, contentKey = (key as Route).contentKey) {
                                    when (key) {
                                        ProfileRoute -> BasicText("account")
                                        is GameDetailsRoute -> {
                                            val kept by rememberSaveable { mutableStateOf("game-page-text") }
                                            BasicText(kept)
                                        }
                                        else -> LibraryScreen(Modifier, parts)
                                    }
                                }
                            },
                        onBack = { navigator.goBack() },
                    )
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.typeThenOpenAccount(harness: ScreenHarness) {
        onNode(hasContentDescription("Search this page")).performTextInput("annsecret")
        waitForIdle()
        harness.navigator.navigate(ProfileRoute)
        waitForIdle()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    @Test
    fun theSameAccountSigningInAgainWhileTheLibraryWasAwaySeesClearedInputs() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
            val harness = ScreenHarness()
            show(harness, SaveableStateRegistry(restoredValues = null) { true }, fake, entryParts(fake))
            typeThenOpenAccount(harness)

            fake.endSession(AuthState.SignedOut)
            waitForIdle()
            fake.signIn("ann", summary(playing = 1))
            waitForIdle()
            harness.navigator.goBack()
            waitForIdle()
            mainClock.advanceTimeBy(1_000)
            waitForIdle()

            assertTrue(!has("annsecret"), "the field")
            assertNull(fake.shelfRequests.last().query, "and the read")
        }

    @Test
    fun anotherAccountAlsoSeesClearedInputs() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
            val harness = ScreenHarness()
            show(harness, SaveableStateRegistry(restoredValues = null) { true }, fake, entryParts(fake))
            typeThenOpenAccount(harness)

            fake.endSession(AuthState.SignedIn("bob"))
            waitForIdle()
            harness.navigator.goBack()
            waitForIdle()
            mainClock.advanceTimeBy(1_000)
            waitForIdle()

            assertTrue(!has("annsecret"), "the field")
            assertNull(fake.shelfRequests.last().query, "and the read")
        }

    @Test
    fun afterTheSessionEndsNothingTheFirstSessionTypedIsLeftToBeSaved() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
            val harness = ScreenHarness()
            show(harness, registry, fake, entryParts(fake))
            typeThenOpenAccount(harness)
            assertTrue(holds(registry.performSave(), "annsecret"), "the text is saved while the session lasts")

            fake.endSession(AuthState.SignedOut)
            waitForIdle()

            assertTrue(!holds(registry.performSave(), "annsecret"), "and gone from what is saved after")
        }

    @Test
    fun theSameSessionKeepsItAcrossARestore() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
            val harness = ScreenHarness()
            show(harness, registry, fake, entryParts(fake))
            typeThenOpenAccount(harness)
            // The session is only checked again, as after a restart: nothing ended.
            fake.signIn("ann", summary(playing = 1))
            waitForIdle()

            assertTrue(holds(registry.performSave(), "annsecret"))
        }

    @Test
    fun aLibraryRestoredWhileTheSessionIsStillBeingReadKeepsItsStateOnceTheSameSessionIsKnown() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
            val harness = ScreenHarness()
            show(harness, registry, fake, entryParts(fake))
            typeThenOpenAccount(harness)
            val saved = registry.performSave()

            runComposeUiTest {
                val restored = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
                restored.endSession(AuthState.Unknown)
                // Back on the account page, as it was left: the Library is away while the session is still unknown.
                val again = ScreenHarness().also { it.navigator.navigate(ProfileRoute) }
                show(again, SaveableStateRegistry(restoredValues = saved) { true }, restored, entryParts(restored))
                // Not knowing the session yet is no reason to forget anything.
                restored.signIn("ann", summary(playing = 1))
                waitForIdle()
                again.navigator.goBack()
                waitForIdle()
                mainClock.advanceTimeBy(1_000)
                waitForIdle()

                assertTrue(has("annsecret"), "the search came back with the same session")
            }
        }

    /** The first process: ann typed a search while the Library showed. Returns what the app saved. */
    private fun ComposeUiTest.annTypedAndSaved(): Map<String, List<Any?>> {
        val registry = SaveableStateRegistry(restoredValues = null) { true }
        val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
        show(ScreenHarness(), registry, fake, entryParts(fake))
        onNode(hasContentDescription("Search this page")).performTextInput("annsecret")
        waitForIdle()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        assertTrue(has("annsecret"))
        return registry.performSave()
    }

    @Test
    fun aSessionThatEndedWhileTheAppWasAwayDoesNotComeBackForTheSameAccountAfterARestore() =
        runComposeUiTest {
            val saved = annTypedAndSaved()
            runComposeUiTest {
                // The app is restored with the session over: the guest Library is on top, and ann signs in from it.
                val restored = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
                restored.endSession(AuthState.SignedOut)
                val again = ScreenHarness()
                show(again, SaveableStateRegistry(restoredValues = saved) { true }, restored, entryParts(restored))
                mainClock.advanceTimeBy(1_000)
                waitForIdle()
                again.navigator.navigate(ProfileRoute)
                waitForIdle()
                restored.signIn("ann", summary(playing = 1))
                waitForIdle()
                again.navigator.goBack()
                waitForIdle()
                mainClock.advanceTimeBy(1_000)
                waitForIdle()

                assertTrue(!has("annsecret"), "the field")
                assertNull(restored.shelfRequests.lastOrNull()?.query, "and the read")
            }
        }

    @Test
    fun theFirstSessionsTextIsNotKeptInWhatIsSavedDuringTheNextAccountsSession() =
        runComposeUiTest {
            val saved = annTypedAndSaved()
            runComposeUiTest {
                val registry = SaveableStateRegistry(restoredValues = saved) { true }
                val restored = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
                restored.endSession(AuthState.SignedOut)
                val again = ScreenHarness()
                show(again, registry, restored, entryParts(restored))
                mainClock.advanceTimeBy(1_000)
                waitForIdle()
                again.navigator.navigate(ProfileRoute)
                waitForIdle()
                mainClock.advanceTimeBy(1_000)
                assertTrue(
                    !holds(registry.performSave(), "annsecret"),
                    "gone as soon as the Library is away, before bob signs in",
                )
                restored.signIn("bob", summary(playing = 1))
                waitForIdle()
                again.navigator.goBack()
                waitForIdle()
                mainClock.advanceTimeBy(1_000)
                waitForIdle()

                assertTrue(
                    !holds(registry.performSave(), "annsecret"),
                    "nothing of ann is saved while bob uses the app",
                )
            }
        }

    @Test
    fun theLibraryThatIsShowingKeepsSavingForTheNewSession() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
            show(ScreenHarness(), registry, fake, entryParts(fake))
            // The session ends and another begins while the Library is on top.
            fake.endSession(AuthState.SignedOut)
            waitForIdle()
            fake.signIn("bob", summary(playing = 1))
            waitForIdle()
            onNode(hasContentDescription("Search this page")).performTextInput("bobtext")
            waitForIdle()
            mainClock.advanceTimeBy(1_000)

            assertTrue(holds(registry.performSave(), "bobtext"), "what bob types is saved for a restart")
        }

    private fun ComposeUiTest.settle() {
        waitForIdle()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    /**
     * After a session ended away and the next account signed in, the next account's own search survives leaving the
     * Library and coming back, and is saved for a restart. A pending drop that is never cleared would take it too
     * (fault Z2).
     */
    @Test
    fun theNextSessionKeepsItsOwnStateAcrossRouteChanges() =
        runComposeUiTest {
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
            val harness = ScreenHarness()
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            show(harness, registry, fake, entryParts(fake))
            fake.endSession(AuthState.SignedOut)
            settle()
            harness.navigator.navigate(ProfileRoute)
            settle()
            fake.signIn("bob", summary(playing = 1))
            settle()
            harness.navigator.goBack()
            settle()
            onNode(hasContentDescription("Search this page")).performTextInput("bobtext")
            settle()
            harness.navigator.navigate(GameDetailsRoute(1))
            settle()
            harness.navigator.navigate(ProfileRoute)
            settle()

            assertTrue(holds(registry.performSave(), "bobtext"), "bob's away Library state is still saved")
            harness.navigator.goBack()
            settle()
            harness.navigator.goBack()
            settle()
            assertTrue(has("bobtext"), "bob's search came back")
        }

    private val listId = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"

    private fun listFake() = fakeLibrary(summary(playing = 1, lists = listOf(list(listId, "Co-op"))), emptyList())

    /**
     * The list page is a Library screen too: a search typed there, a session that ended while it was away, and a
     * restart with the same account signing in again must not bring the old search back (fault Z11).
     */
    @Test
    fun aListPageWhoseSessionEndedAwayDoesNotComeBackForTheSameAccountAfterARestore() =
        runComposeUiTest {
            val first = SaveableStateRegistry(restoredValues = null) { true }
            val fake = listFake()
            val harness = ScreenHarness().also { it.navigator.navigate(LibraryListRoute(listId)) }
            show(harness, first, fake, entryParts(fake))
            settle()
            onNode(hasContentDescription("Search this page")).performTextInput("annsecret")
            settle()
            assertTrue(has("annsecret"))
            val saved = first.performSave()
            assertTrue(holds(saved, "annsecret"), "the text is saved while the session lasts")

            runComposeUiTest {
                val restored = listFake()
                restored.endSession(AuthState.SignedOut)
                val again = ScreenHarness().also { it.navigator.navigate(LibraryListRoute(listId)) }
                val registry = SaveableStateRegistry(restoredValues = saved) { true }
                show(again, registry, restored, entryParts(restored))
                settle()
                again.navigator.navigate(ProfileRoute)
                settle()
                assertTrue(!holds(registry.performSave(), "annsecret"), "dropped once the list page is away")
                restored.signIn("ann", summary(playing = 1, lists = listOf(list(listId, "Co-op"))))
                settle()
                again.navigator.goBack()
                settle()

                assertTrue(!has("annsecret"), "the field")
                assertNull(restored.listRequests.lastOrNull()?.query, "and the read")
            }
        }

    @Test
    fun endingTheSessionForgetsOnlyTheLibraryAndLeavesOtherScreensAlone() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val fake = fakeLibrary(summary(playing = 1), listOf(game(1, "Ann Game")))
            val harness = ScreenHarness()
            show(harness, registry, fake, entryParts(fake))
            onNode(hasContentDescription("Search this page")).performTextInput("annsecret")
            waitForIdle()
            harness.navigator.navigate(GameDetailsRoute(1))
            waitForIdle()
            harness.navigator.navigate(ProfileRoute)
            waitForIdle()
            mainClock.advanceTimeBy(1_000)

            fake.endSession(AuthState.SignedOut)
            waitForIdle()

            val saved = registry.performSave()
            assertTrue(!holds(saved, "annsecret"), "the Library's is gone")
            assertTrue(holds(saved, "game-page-text"), "a game page's stays")
        }
}
