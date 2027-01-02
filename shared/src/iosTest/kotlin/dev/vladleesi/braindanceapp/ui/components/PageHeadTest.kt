// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.NavigationState
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SettingsProfileRoute
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** The running head of a deeper page names the page above it and leads there. */
@OptIn(ExperimentalTestApi::class)
class PageHeadTest {
    private val discover = NavBackStack<NavKey>(BottomBarRoute.DiscoverRoute)
    private val navigator =
        Navigator(
            NavigationState(
                startRoute = BottomBarRoute.HomeRoute,
                topLevelRoute = mutableStateOf(BottomBarRoute.DiscoverRoute),
                backStacks =
                    BottomBarRoute.routes.associateWith {
                        if (it == BottomBarRoute.DiscoverRoute) discover else NavBackStack<NavKey>(it)
                    },
            ),
        )

    private fun press(
        name: String,
        above: @Composable () -> PageAbove?,
    ) = runComposeUiTest {
        setContent {
            BraindanceTheme {
                CompositionLocalProvider(LocalNavigator provides navigator) {
                    above()?.let { PageHead(above = it) }
                }
            }
        }
        // The strap draws capitals, and its text stays as written for screen readers.
        onNodeWithText(name).performClick()
        waitForIdle()
    }

    @Test
    fun aListLeadsBackToTheMainPageOfItsTab() {
        discover.add(CompilationRoute(Compilation.AllTime))

        press("Discover") { rememberTabAbove() }

        assertEquals(BottomBarRoute.DiscoverRoute, navigator.state.topLevelRoute)
        assertEquals(listOf<NavKey>(BottomBarRoute.DiscoverRoute), discover.toList())
    }

    @Test
    fun aPartOfSettingsGoesBackToTheSettingsUnderIt() {
        discover.addAll(listOf(ProfileRoute, SettingsProfileRoute))

        press("Settings") { rememberSettingsAbove() }

        assertEquals(listOf(BottomBarRoute.DiscoverRoute, ProfileRoute), discover.toList())
    }

    @Test
    fun aPartOfSettingsOpenedByALinkOpensSettingsOnTop() {
        discover.add(SettingsProfileRoute)

        press("Settings") { rememberSettingsAbove() }

        assertEquals(listOf(BottomBarRoute.DiscoverRoute, SettingsProfileRoute, ProfileRoute), discover.toList())
    }
}
