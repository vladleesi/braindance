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
import dev.vladleesi.braindanceapp.navigation.routes.SettingsSection
import dev.vladleesi.braindanceapp.navigation.routes.SignInRoute
import dev.vladleesi.braindanceapp.navigation.routes.SingleInstanceRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute

/** The page this route shows, or null for a route without an address of its own. */
internal fun NavKey.toAppPage(): AppPage? =
    when (this) {
        BottomBarRoute.HomeRoute -> AppPage.Home
        BottomBarRoute.DiscoverRoute -> AppPage.Discover
        BottomBarRoute.ReleasesRoute -> AppPage.Releases
        BottomBarRoute.NewsRoute -> AppPage.News
        BottomBarRoute.LibraryRoute -> AppPage.Library()
        ProfileRoute -> AppPage.Settings()
        SettingsProfileRoute -> AppPage.Settings(SettingsSection.Profile)
        SignInRoute -> AppPage.SignIn
        AccountRoute -> AppPage.Settings(SettingsSection.Security)
        is CompilationRoute -> AppPage.List(compilation)
        is EventsRoute -> AppPage.Events(id)
        is GameDetailsRoute -> AppPage.Game(id)
        is GiveawayDetailsRoute -> AppPage.Giveaway(id)
        is LibraryListRoute -> AppPage.LibraryList(listId)
        is UserRoute -> AppPage.User(handle, section, listId)
        else -> null
    }

/**
 * The route that shows [this] page, or null for a page only the Web app draws, such as About. The Android app links
 * claim none of those addresses, so a link to one reaches the app only if another app hands it over, and then opens
 * nothing new.
 */
internal fun AppPage.toRoute(): NavKey? =
    when (this) {
        AppPage.Home -> BottomBarRoute.HomeRoute
        AppPage.Discover -> BottomBarRoute.DiscoverRoute
        AppPage.Releases -> BottomBarRoute.ReleasesRoute
        AppPage.News -> BottomBarRoute.NewsRoute
        // The apps have no import yet, so its links open the library.
        is AppPage.Library, AppPage.LibraryImport -> BottomBarRoute.LibraryRoute
        is AppPage.LibraryList -> LibraryListRoute(id)
        is AppPage.User -> UserRoute(handle, section, listId)
        // A phone shows Appearance in the list of Settings, as the Web app does.
        is AppPage.Settings ->
            when (section) {
                null, SettingsSection.Appearance -> ProfileRoute
                SettingsSection.Profile -> SettingsProfileRoute
                SettingsSection.Security -> AccountRoute
            }
        AppPage.SignIn -> SignInRoute
        is AppPage.List -> CompilationRoute(compilation)
        is AppPage.Events -> EventsRoute(id)
        is AppPage.Game -> GameDetailsRoute(id)
        is AppPage.Giveaway -> GiveawayDetailsRoute(id)
        AppPage.About, is AppPage.Changelog, AppPage.Roadmap, AppPage.Links -> null
    }

/**
 * The navigation to start with when the app opens at [linked], such as the screen of the link that launched it, over
 * [snapshot], the navigation it would otherwise show, if any. When the current screen is already [linked], [snapshot]
 * stays as it is. A tab's link opens that tab at its root, and any other screen, such as a game or Profile, opens on
 * top of the current tab. Without a link, [snapshot] is used as it is.
 */
internal fun applyDeepLink(
    snapshot: NavigationSnapshot?,
    linked: NavKey?,
    startRoute: NavKey,
    topLevelRoutes: Set<NavKey>,
): NavigationSnapshot? {
    linked ?: return snapshot
    val topLevel = snapshot?.topLevelRoute ?: startRoute
    val stacks = snapshot?.backStacks ?: listOf(listOf(startRoute))
    val current = snapshot?.backStack(topLevel) ?: listOf(topLevel)
    if (current.last().isSameScreen(linked)) return snapshot
    if (linked in topLevelRoutes) {
        // A tab's address is that tab's root screen, so its stack starts over at the root.
        val withTab = stacks.filterNot { it.first() == linked } + listOf(listOf(linked))
        return NavigationSnapshot(NavigationSnapshot.VERSION, linked, withTab)
    }
    // A single-instance screen open in another tab moves to the current one.
    val others = if (linked is SingleInstanceRoute) stacks.map { stack -> stack.filterNot { it == linked } } else stacks
    val opened = others.map { if (it.first() == topLevel) it + linked else it }
    val withCurrent = if (opened.any { it.first() == topLevel }) opened else opened + listOf(current + linked)
    return NavigationSnapshot(NavigationSnapshot.VERSION, topLevel, withCurrent)
}
