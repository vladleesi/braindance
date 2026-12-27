// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import dev.vladleesi.braindanceapp.navigation.routes.AccountRoute
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SettingsProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import kotlin.test.Test

/** A route that is saved must find its screen when it is restored: an unregistered one crashes the app (C3-18). */
class RouteRegistrationTest {
    @Test
    fun everyRouteTheAppCanSaveHasAScreen() {
        val provider = entryProvider<NavKey> { registerRoutes() }
        val keys =
            BottomBarRoute.routes +
                listOf(
                    ProfileRoute,
                    SignInRoute,
                    AccountRoute,
                    SettingsProfileRoute,
                    GameDetailsRoute(1),
                    GiveawayDetailsRoute(1),
                    EventsRoute(),
                    EventsRoute(1),
                    CompilationRoute(Compilation.Popular),
                    LibraryListRoute("4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"),
                    UserRoute("ann_plays"),
                    UserRoute("ann_plays", UserSection.Lists, "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"),
                )
        // An unregistered key makes the provider throw.
        for (key in keys) provider(key)
    }
}
