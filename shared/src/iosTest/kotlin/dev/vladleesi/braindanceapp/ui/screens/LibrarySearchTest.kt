// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.NavigationState
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.system.LibraryViewChoice
import dev.vladleesi.braindanceapp.system.LibraryViewMode
import dev.vladleesi.braindanceapp.system.LocalLibraryViewChoice
import dev.vladleesi.braindanceapp.ui.library.fakeLibrary
import dev.vladleesi.braindanceapp.ui.library.libraryParts
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The Library searches only through the field in its tab. The top bar holds no search button that leaves for Discover:
 * it was a second way to search that the design does not have. The site-wide search stays on Discover and Home.
 */
@OptIn(ExperimentalTestApi::class)
class LibrarySearchTest {
    private fun navigator() =
        Navigator(
            NavigationState(
                startRoute = BottomBarRoute.HomeRoute,
                topLevelRoute = mutableStateOf(BottomBarRoute.LibraryRoute),
                backStacks = BottomBarRoute.routes.associateWith { NavBackStack<NavKey>(it) },
            ),
        )

    @Test
    fun theLibraryHasNoSearchGamesButtonInItsTopBar() =
        runComposeUiTest {
            val navigator = navigator()
            setContent {
                CompositionLocalProvider(
                    LocalNavigator provides navigator,
                    LocalLibraryViewChoice provides LibraryViewChoice(LibraryViewMode.Grid) {},
                ) {
                    BraindanceTheme { LibraryScreen(Modifier, libraryParts(fakeLibrary())) }
                }
            }
            waitForIdle()

            assertEquals(0, onAllNodes(hasContentDescription("Search games")).fetchSemanticsNodes().size)
            assertEquals(BottomBarRoute.LibraryRoute, navigator.state.topLevelRoute)
            assertFalse(navigator.isSearchFocusRequested.value)
        }

    @Test
    fun theSearchByNameFieldSearchesTheLibraryAndStaysOnIt() =
        runComposeUiTest {
            val navigator = navigator()
            val fake = fakeLibrary()
            setContent {
                CompositionLocalProvider(
                    LocalNavigator provides navigator,
                    LocalLibraryViewChoice provides LibraryViewChoice(LibraryViewMode.Grid) {},
                ) {
                    BraindanceTheme { LibraryScreen(Modifier, libraryParts(fake)) }
                }
            }
            waitForIdle()

            onNodeWithText("Search by name").assertExists()
            onNode(hasContentDescription("Search this page")).performTextInput("zel")
            waitUntil(timeoutMillis = 3_000) { fake.shelfRequests.any { it.query == "zel" } }

            assertTrue(fake.shelfRequests.any { it.query == "zel" })
            assertEquals(BottomBarRoute.LibraryRoute, navigator.state.topLevelRoute)
            onNodeWithContentDescription("Clear search").assertExists()
        }
}
