// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.savedstate.serialization.SavedStateConfiguration
import dev.vladleesi.braindanceapp.navigation.routes.Route
import kotlinx.serialization.PolymorphicSerializer

/**
 * Create a navigation state that persists config changes and process death. [launchRoute] is the screen of the link
 * that launched the app, if any. It opens on top of the start screen.
 */
@Composable
fun rememberNavigationState(
    startRoute: NavKey,
    topLevelRoutes: Set<NavKey>,
    launchRoute: NavKey? = null,
): NavigationState {
    // Only used as initial values. Platform saved state still takes precedence, so a recreated app never opens its
    // launch link again.
    val restored = remember(topLevelRoutes) { applyDeepLink(null, launchRoute, startRoute, topLevelRoutes) }

    val topLevelRoute =
        rememberSerializable(
            startRoute,
            topLevelRoutes,
            stateSerializer = PolymorphicSerializer(NavKey::class),
            configuration = SavedStateConfiguration { serializersModule = navSerializersModule },
        ) {
            mutableStateOf(restored?.topLevelRoute ?: startRoute)
        }

    val backStacks =
        topLevelRoutes.associateWith { key ->
            rememberNavBackStack(
                configuration =
                    SavedStateConfiguration {
                        serializersModule = navSerializersModule
                    },
                elements = (restored?.backStack(key) ?: listOf(key)).toTypedArray(),
            )
        }

    val state =
        remember(startRoute, topLevelRoutes) {
            NavigationState(startRoute, topLevelRoute, backStacks)
        }
    return state
}

/**
 * State holder for navigation state.
 *
 * @param startRoute - the start route. The user will exit the app through this route.
 * @param topLevelRoute - the current top level route
 * @param backStacks - the back stacks for each top level route
 */
class NavigationState(
    val startRoute: NavKey,
    topLevelRoute: MutableState<NavKey>,
    val backStacks: Map<NavKey, NavBackStack<NavKey>>,
) {
    var topLevelRoute: NavKey by topLevelRoute

    /** Where each tab's screens keep what they saved, so it can be dropped for screens that are not showing. */
    private val savedStateHolders = mutableMapOf<NavKey, SaveableStateHolder>()

    internal fun keepSavedStateIn(
        tab: NavKey,
        holder: SaveableStateHolder,
    ) {
        savedStateHolders[tab] = holder
    }

    /** The screen on top of the back stack. During a transition the screen it replaces is composed as well. */
    val showingRoute: NavKey?
        get() = stacksInUse.lastOrNull()?.let { backStacks[it]?.lastOrNull() }

    /**
     * Forgets what the screens of the routes that [matching] chooses saved, so it is not kept in memory or written out
     * with the next save. It is for screens that are away: they are not composed, so they cannot forget by themselves,
     * and their tab's holder would carry what they saved into every later save. The one screen that is showing is left
     * alone, because a holder stops saving a showing screen once it is told to forget it: it resets itself, and is
     * forgotten later, when it is away. An equal route in another stack is another screen, and is forgotten.
     */
    fun forgetSavedState(matching: (NavKey) -> Boolean) {
        val showingTab = stacksInUse.lastOrNull()
        for ((tab, stack) in backStacks) {
            val holder = savedStateHolders[tab] ?: continue
            for ((index, route) in stack.withIndex()) {
                val showing = tab == showingTab && index == stack.lastIndex
                if (!showing && matching(route)) (route as? Route)?.let { holder.removeState(it.contentKey) }
            }
        }
    }

    val stacksInUse: List<NavKey>
        get() =
            if (topLevelRoute == startRoute) {
                listOf(startRoute)
            } else {
                listOf(startRoute, topLevelRoute)
            }
}

/**
 * Convert NavigationState into NavEntries.
 */
@Composable
fun NavigationState.toEntries(entryProvider: (NavKey) -> NavEntry<NavKey>): SnapshotStateList<NavEntry<NavKey>> {
    val decoratedEntries =
        backStacks.mapValues { (topLevelRoute, stack) ->
            // Keyed per tab, so each tab's saved state and ViewModels stay tied to that tab rather than to its position
            // in this loop; the same route open in two tabs keeps two ViewModels (see NavEntryViewModelScopeTest). The
            // key is the tab's class name and not the route: an `object` hashes by identity, and a key's hash names
            // where saved state is stored, so a hash that changes between processes would lose it all after a kill.
            key(topLevelRoute::class.qualifiedName ?: topLevelRoute.toString()) {
                val holder = rememberSaveableStateHolder()
                keepSavedStateIn(topLevelRoute, holder)
                val decorators =
                    listOf(
                        rememberSaveableStateHolderNavEntryDecorator<NavKey>(holder),
                        // Gives each entry its own ViewModelStore, cleared when the entry is popped.
                        rememberViewModelStoreNavEntryDecorator<NavKey>(),
                    )
                rememberDecoratedNavEntries(
                    backStack = stack,
                    entryDecorators = decorators,
                    entryProvider = entryProvider,
                )
            }
        }

    return stacksInUse
        .flatMap { decoratedEntries[it].orEmpty() }
        .toMutableStateList()
}
