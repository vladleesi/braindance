// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.compose.LocalSavedStateRegistryOwner
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.Route
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What the app's navigation forgets and keeps (C3-15, K12) and how it keeps each tab's screens apart. The real
 * `toEntries`, with its holders, is used, and what is saved is read from the registry.
 */
@OptIn(ExperimentalTestApi::class)
class NavigationForgetTest {
    private val listRoute = LibraryListRoute("4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b")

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

    private fun navigator() =
        Navigator(
            NavigationState(
                startRoute = BottomBarRoute.HomeRoute,
                topLevelRoute = mutableStateOf(BottomBarRoute.HomeRoute),
                backStacks = BottomBarRoute.routes.associateWith { NavBackStack<NavKey>(it) },
            ),
        )

    /**
     * Every screen saves what [texts] hands out, in the order screens are first composed, so which screen's state is
     * in the registry can be told by its text.
     */
    private fun ComposeUiTest.show(
        navigator: Navigator,
        registry: SaveableStateRegistry,
        texts: ArrayDeque<String>,
    ) {
        setContent {
            val host = remember { Host() }
            CompositionLocalProvider(
                LocalSaveableStateRegistry provides registry,
                LocalViewModelStoreOwner provides host,
                LocalSavedStateRegistryOwner provides host,
                LocalLifecycleOwner provides host,
                LocalDensity provides Density(1f),
                LocalNavigator provides navigator,
            ) {
                NavDisplay(
                    entries =
                        navigator.state.toEntries { key ->
                            NavEntry(key, contentKey = (key as Route).contentKey) {
                                val text by rememberSaveable { mutableStateOf(texts.removeFirst()) }
                                BasicText(text)
                            }
                        },
                    onBack = { navigator.goBack() },
                )
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.open(
        navigator: Navigator,
        route: NavKey,
    ) {
        navigator.navigate(route)
        waitForIdle()
        mainClock.advanceTimeBy(1000)
        waitForIdle()
    }

    private fun isLibraryScreen(route: NavKey) = route is BottomBarRoute.LibraryRoute || route is LibraryListRoute

    @Test
    fun forgettingTouchesOnlyWhatIsAskedForAndLeavesOtherScreensState() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val navigator = navigator()
            show(
                navigator,
                registry,
                ArrayDeque(listOf("home-text", "library-text", "game-text", "list-text", "top-text")),
            )
            open(navigator, BottomBarRoute.LibraryRoute)
            open(navigator, GameDetailsRoute(1))
            open(navigator, listRoute)
            open(navigator, GameDetailsRoute(2))

            navigator.state.forgetSavedState(::isLibraryScreen)

            val saved = registry.performSave()
            assertFalse(holds(saved, "library-text"), "the Library's is gone")
            assertFalse(holds(saved, "list-text"), "and so is the list page's")
            assertTrue(holds(saved, "game-text"), "a game page's stays")
            assertTrue(holds(saved, "home-text"), "and Home's")
        }

    @Test
    fun theScreenThatIsShowingIsNotForgottenSoItKeepsSaving() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val navigator = navigator()
            show(navigator, registry, ArrayDeque(listOf("home-text", "library-text")))
            open(navigator, BottomBarRoute.LibraryRoute)

            navigator.state.forgetSavedState(::isLibraryScreen)

            assertTrue(holds(registry.performSave(), "library-text"), "the Library on top is still saved")
        }

    @Test
    fun anEqualRouteInAnotherTabIsForgottenWhileTheOneShowingIsKept() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val navigator = navigator()
            show(
                navigator,
                registry,
                ArrayDeque(listOf("home-text", "library-text", "library-list-text", "home-list-text")),
            )
            open(navigator, BottomBarRoute.LibraryRoute)
            open(navigator, listRoute)
            // The same list page, equal to the first, open in the start tab and showing now.
            open(navigator, BottomBarRoute.HomeRoute)
            open(navigator, listRoute)

            navigator.state.forgetSavedState(::isLibraryScreen)

            val saved = registry.performSave()
            assertFalse(holds(saved, "library-list-text"), "the one in the Library tab is gone")
            assertTrue(holds(saved, "home-list-text"), "the one showing stays")
        }

    @Test
    fun eachTabKeepsItsOwnScreensStateEvenForAnEqualRoute() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val navigator = navigator()
            show(
                navigator,
                registry,
                ArrayDeque(listOf("home-text", "library-text", "library-list-text", "home-list-text")),
            )
            open(navigator, BottomBarRoute.LibraryRoute)
            open(navigator, listRoute)
            open(navigator, BottomBarRoute.HomeRoute)
            open(navigator, listRoute)
            // Back and forth between the tabs: each list page shows its own text again.
            open(navigator, BottomBarRoute.LibraryRoute)
            open(navigator, BottomBarRoute.HomeRoute)

            val saved = registry.performSave()
            assertTrue(
                holds(saved, "library-list-text") && holds(saved, "home-list-text"),
                "both are kept apart: $saved",
            )
            assertEquals(2, listOf("library-list-text", "home-list-text").count { holds(saved, it) })
        }
}
