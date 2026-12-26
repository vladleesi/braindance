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
import androidx.compose.ui.test.onNodeWithText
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
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.Route
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * What a screen saved in its navigation entry comes back after the process was killed (J11, LS24). The same route is a
 * different object in the next process: an `object` hashes by identity, so nothing may be keyed by that.
 */
@OptIn(ExperimentalTestApi::class)
class NavigationRestoreTest {
    /** A tab route that is equal to every other one, as a restored `object` is, but hashes differently each run. */
    private class Tab(
        private val hash: Int,
    ) : NavKey {
        override fun equals(other: Any?) = other is Tab

        override fun hashCode() = hash

        override fun toString() = "Tab"
    }

    private data class Detail(
        val id: String,
    ) : NavKey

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

    private class Screen {
        var count = 0
        var set: (Int) -> Unit = {}
    }

    private fun ComposeUiTest.show(
        registry: SaveableStateRegistry,
        tab: Tab,
        screen: Screen,
    ) {
        setContent {
            val host = remember { Host() }
            CompositionLocalProvider(
                LocalSaveableStateRegistry provides registry,
                LocalLifecycleOwner provides host,
                LocalViewModelStoreOwner provides host,
                LocalSavedStateRegistryOwner provides host,
                LocalDensity provides Density(1f),
            ) {
                val state =
                    remember {
                        NavigationState(tab, mutableStateOf(tab), mapOf(tab to NavBackStack<NavKey>(tab, Detail("x"))))
                    }
                NavDisplay(
                    entries =
                        state.toEntries { key ->
                            NavEntry(key, contentKey = key.toString()) {
                                var count by rememberSaveable { mutableStateOf(0) }
                                screen.count = count
                                screen.set = { count = it }
                                BasicText("count=$count")
                            }
                        },
                    onBack = {},
                )
            }
        }
        waitForIdle()
    }

    @Test
    fun aScreensSavedStateComesBackWhenTheTabRouteHashesDifferentlyInTheNextProcess() =
        runComposeUiTest {
            val registry = SaveableStateRegistry(restoredValues = null) { true }
            val first = Screen()
            show(registry, Tab(hash = 1), first)
            first.set(7)
            waitForIdle()
            onNodeWithText("count=7").assertExists()
            val saved = registry.performSave()

            // The next process: the same state, a tab route with another hash.
            runComposeUiTest {
                val second = Screen()
                show(SaveableStateRegistry(restoredValues = saved) { true }, Tab(hash = 2), second)
                onNodeWithText("count=7").assertExists()
            }
        }

    @Test
    fun theRoutesOfTheAppHaveKeysThatDoNotChangeBetweenProcesses() {
        val routes: List<Route> =
            BottomBarRoute.routes + ProfileRoute + LibraryListRoute("4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b")
        for (route in routes) assertFalse('@' in route.contentKey, "${route.contentKey} holds an identity hash")
        assertEquals(
            "LibraryListRoute(listId=4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b)",
            routes.last().contentKey.substringAfterLast('.'),
        )
    }
}
