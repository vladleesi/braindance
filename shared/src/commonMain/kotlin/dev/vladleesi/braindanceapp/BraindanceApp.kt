// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.config.LocalAppEndpoints
import dev.vladleesi.braindanceapp.data.library.LibraryRepository
import dev.vladleesi.braindanceapp.navigation.AppLinkHandler
import dev.vladleesi.braindanceapp.navigation.AppLinkInbox
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.appLinkRoute
import dev.vladleesi.braindanceapp.navigation.rememberNavigationState
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.persistence.library.LibrarySync
import dev.vladleesi.braindanceapp.system.LocalChangelogSeen
import dev.vladleesi.braindanceapp.system.LocalLibraryViewChoice
import dev.vladleesi.braindanceapp.system.LocalThemeChoice
import dev.vladleesi.braindanceapp.system.rememberChangelogSeen
import dev.vladleesi.braindanceapp.system.rememberLibraryViewChoice
import dev.vladleesi.braindanceapp.system.rememberThemeChoice
import dev.vladleesi.braindanceapp.ui.account.LostChangesHost
import dev.vladleesi.braindanceapp.ui.components.LocalOverlayHost
import dev.vladleesi.braindanceapp.ui.components.LocalStatusBarIcons
import dev.vladleesi.braindanceapp.ui.components.NavigationGraph
import dev.vladleesi.braindanceapp.ui.components.NavigationScaffold
import dev.vladleesi.braindanceapp.ui.components.OverlayHost
import dev.vladleesi.braindanceapp.ui.components.OverlayHostLayout
import dev.vladleesi.braindanceapp.ui.components.StatusBarIcons
import dev.vladleesi.braindanceapp.ui.library.ForegroundHosts
import dev.vladleesi.braindanceapp.ui.library.ForgetLibraryScreensOnSignOut
import dev.vladleesi.braindanceapp.ui.library.LibraryForeground
import dev.vladleesi.braindanceapp.ui.library.LibraryNoticeHost
import dev.vladleesi.braindanceapp.ui.library.LocalLogSavedNotice
import dev.vladleesi.braindanceapp.ui.library.LogSavedNotice
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.utils.ImageLoaderInitializer
import org.koin.compose.koinInject

/**
 * The app. Hosts pass the link to the Web app that launched them as [launchLink], and later links as they arrive
 * through [appLinks]. The app draws under a status bar with no background of its own, and
 * [onLightStatusBarIconsChanged] says whether its icons should be light: in the dark theme, and over a hero's art.
 */
@Composable
fun BraindanceApp(
    modifier: Modifier = Modifier,
    launchLink: String? = null,
    appLinks: AppLinkInbox? = null,
    onLightThemeChanged: (Boolean) -> Unit = {},
    onThemeOverrideChanged: (Boolean?) -> Unit = {},
    onLightStatusBarIconsChanged: (Boolean) -> Unit = {},
) {
    // Coil documents this as safe to call repeatedly; an image loader that already exists is never replaced.
    ImageLoaderInitializer.initialize()
    val endpoints = koinInject<AppEndpoints>()

    val navigationState =
        rememberNavigationState(
            startRoute = BottomBarRoute.HomeRoute,
            topLevelRoutes = BottomBarRoute.routes.toSet(),
            launchRoute = remember(launchLink, endpoints) { appLinkRoute(launchLink, endpoints.webOrigin) },
        )

    val navigator = remember { Navigator(navigationState) }
    ForgetLibraryScreensOnSignOut(koinInject<LibraryRepository>().account, navigationState)
    AppLinkHandler(appLinks, navigator, endpoints.webOrigin)
    val overlayHost = remember { OverlayHost() }
    val library = koinInject<LibraryRepository>()
    LibraryForeground(koinInject<LibrarySync>(), koinInject<ForegroundHosts>())
    val theme = rememberThemeChoice()
    val libraryView = rememberLibraryViewChoice()
    val changelogSeen = rememberChangelogSeen()
    val lightOverride = theme.mode.lightOverride
    val lightTheme = lightOverride ?: !isSystemInDarkTheme()
    LaunchedEffect(lightTheme) { onLightThemeChanged(lightTheme) }
    LaunchedEffect(lightOverride) { onThemeOverrideChanged(lightOverride) }
    val statusBarIcons = remember { StatusBarIcons() }
    val logSaved = remember { LogSavedNotice() }
    val lightStatusBarIcons = !lightTheme || statusBarIcons.overDarkArt
    LaunchedEffect(lightStatusBarIcons) { onLightStatusBarIconsChanged(lightStatusBarIcons) }

    CompositionLocalProvider(
        LocalNavigator provides navigator,
        LocalAppEndpoints provides endpoints,
        LocalOverlayHost provides overlayHost,
        LocalThemeChoice provides theme,
        LocalLibraryViewChoice provides libraryView,
        LocalChangelogSeen provides changelogSeen,
        LocalStatusBarIcons provides statusBarIcons,
        LocalLogSavedNotice provides logSaved,
    ) {
        BraindanceTheme(darkTheme = !lightTheme) {
            OverlayHostLayout(overlayHost) {
                NavigationScaffold(
                    modifier = modifier,
                    messages = { LostChangesHost() },
                    toasts = {
                        LibraryNoticeHost(
                            repository = library,
                            onViewList = { listId -> navigator.openLink(LibraryListRoute(listId)) },
                            saved = logSaved,
                        )
                    },
                ) { contentModifier ->
                    NavigationGraph(modifier = contentModifier)
                }
            }
        }
    }
}
