// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.NavigationState
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.ui.components.LocalModalCover
import dev.vladleesi.braindanceapp.ui.components.ModalCover
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme

/** What a screen needs around it: a navigator, Back, and the cover that dialogs and the picker register with. */
@OptIn(ExperimentalTestApi::class)
internal class ScreenHarness(
    val topLevel: BottomBarRoute = BottomBarRoute.LibraryRoute,
) {
    val navigator =
        Navigator(
            NavigationState(
                startRoute = BottomBarRoute.HomeRoute,
                topLevelRoute = mutableStateOf(topLevel),
                backStacks = BottomBarRoute.routes.associateWith { NavBackStack<NavKey>(it) },
            ),
        )
    val cover = ModalCover()
    private val dispatcher = NavigationEventDispatcher()
    val back = DirectNavigationEventInput().also(dispatcher::addInput)
    private val lifecycleOwner =
        object : LifecycleOwner {
            override val lifecycle: Lifecycle get() = this@ScreenHarness.lifecycle
        }

    /** The screen's lifecycle: resumed from the start, and a test moves it to pause the app. */
    val lifecycle: LifecycleRegistry = LifecycleRegistry.createUnsafe(lifecycleOwner)

    init {
        lifecycle.currentState = Lifecycle.State.RESUMED
    }

    fun stack(tab: NavKey = topLevel): List<NavKey> =
        navigator.state.backStacks
            .getValue(tab)
            .toList()

    fun ComposeUiTest.show(content: @Composable () -> Unit) {
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher = dispatcher
            }
        setContent {
            CompositionLocalProvider(
                LocalNavigator provides navigator,
                LocalModalCover provides cover,
                LocalNavigationEventDispatcherOwner provides owner,
                LocalLifecycleOwner provides lifecycleOwner,
            ) {
                BraindanceTheme { content() }
            }
        }
    }
}
