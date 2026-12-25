// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routes.AccountRoute
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SettingsProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** Every route must be registered here to be saved or restored. */
internal val navSerializersModule =
    SerializersModule {
        polymorphic(NavKey::class) {
            // Bottom bar
            subclass(BottomBarRoute.HomeRoute::class)
            subclass(BottomBarRoute.DiscoverRoute::class)
            subclass(BottomBarRoute.ReleasesRoute::class)
            subclass(BottomBarRoute.NewsRoute::class)
            subclass(BottomBarRoute.LibraryRoute::class)

            // Other routes
            subclass(ProfileRoute::class)
            subclass(SignInRoute::class)
            subclass(AccountRoute::class)
            subclass(SettingsProfileRoute::class)
            subclass(GameDetailsRoute::class)
            subclass(GiveawayDetailsRoute::class)
            subclass(EventsRoute::class)
            subclass(CompilationRoute::class)
            subclass(LibraryListRoute::class)
            subclass(UserRoute::class)
        }
    }

/** The selected tab and every tab's back stack. Each stack starts with its tab route. */
internal data class NavigationSnapshot(
    val version: Int,
    val topLevelRoute: NavKey,
    val backStacks: List<List<NavKey>>,
) {
    fun backStack(topLevelRoute: NavKey): List<NavKey>? = backStacks.firstOrNull { it.first() == topLevelRoute }

    companion object {
        const val VERSION = 1
    }
}
