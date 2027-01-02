// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.discover.DiscoverScreen
import dev.vladleesi.braindanceapp.ui.discover.DiscoverViewModel
import dev.vladleesi.braindanceapp.ui.library.LibraryListScreen
import dev.vladleesi.braindanceapp.ui.library.LibraryScreen
import dev.vladleesi.braindanceapp.ui.library.ScreenHarness
import dev.vladleesi.braindanceapp.ui.library.fakeLibrary
import dev.vladleesi.braindanceapp.ui.library.libraryParts
import dev.vladleesi.braindanceapp.ui.news.NewsScreen
import dev.vladleesi.braindanceapp.ui.releases.ReleasesScreen
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
import kotlinx.coroutines.Dispatchers
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** The main tabs share one head, so nothing in it moves when the player goes from one tab to another. */
@OptIn(ExperimentalTestApi::class)
class TabHeadPositionTest {
    private data class HeadPlace(
        val titleStart: Dp,
        val titleTop: Dp,
        val profileTop: Dp,
        val profileEnd: Dp,
    ) {
        fun isAt(other: HeadPlace): Boolean =
            abs((titleStart - other.titleStart).value) < TOLERANCE &&
                abs((titleTop - other.titleTop).value) < TOLERANCE &&
                abs((profileTop - other.profileTop).value) < TOLERANCE &&
                abs((profileEnd - other.profileEnd).value) < TOLERANCE
    }

    private fun ComposeUiTest.showTab(
        title: String,
        width: Int,
        fontScale: Float,
    ) {
        val harness = ScreenHarness()
        val client = mockBackendClient(Dispatchers.Default) { respondJson("[]") }
        val search = GameSearchViewModel(GameSearchRepo(GamesRemote(client)), analytics = noAnalytics)
        val discover = DiscoverViewModel(HomeRepo(GamesRemote(client)))
        val parts = libraryParts(fakeLibrary())
        setContent {
            harness.Around {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    val window = Modifier.requiredSize(width.dp, WINDOW_HEIGHT.dp)
                    when (title) {
                        "Discover" -> DiscoverScreen(window, search, discoverViewModel = discover)
                        "Releases" -> ReleasesScreen(window)
                        "News" -> NewsScreen(window)
                        else -> LibraryScreen(window, parts)
                    }
                }
            }
        }
    }

    private fun placeOf(
        title: String,
        width: Int,
        fontScale: Float,
    ): HeadPlace {
        var place: HeadPlace? = null
        runComposeUiTest {
            showTab(title, width, fontScale)
            val words = onNode(hasText(title) and isHeading()).getUnclippedBoundsInRoot()
            val profile = onNodeWithContentDescription("Settings").getUnclippedBoundsInRoot()
            place = HeadPlace(words.left, words.top, profile.top, profile.right)
        }
        return checkNotNull(place)
    }

    private fun assertHeadsStay(
        width: Int,
        fontScale: Float = 1f,
    ) {
        val places = listOf("Discover", "Releases", "News", "Library").associateWith { placeOf(it, width, fontScale) }
        val first = places.values.first()
        assertTrue(places.values.all { it.isAt(first) }, "at $width dp and text $fontScale: $places")
    }

    /** An opened list has its bar inside the grid of games, and [BackOnlyFrame] is the bar every other page has. */
    @Test
    fun anOpenedListHasItsBackButtonWhereEveryPageHasIt() {
        val tops =
            listOf(false, true).map { openedList ->
                var top = 0.dp
                runComposeUiTest {
                    setContent {
                        ScreenHarness().Around {
                            val window = Modifier.requiredSize(PHONE_WIDTH.dp, WINDOW_HEIGHT.dp)
                            if (openedList) {
                                LibraryListScreen(LibraryListRoute(LIST_ID), window, libraryParts(fakeLibrary()))
                            } else {
                                BackOnlyFrame(onBack = {}, modifier = window) {}
                            }
                        }
                    }
                    top = onNodeWithContentDescription("Back").getUnclippedBoundsInRoot().top
                }
                top
            }
        assertTrue(abs((tops[0] - tops[1]).value) < TOLERANCE, "every page's and the list's: $tops")
    }

    @Test
    fun theHeadStaysOnTheNarrowestPhone() = assertHeadsStay(width = 320)

    @Test
    fun theHeadStaysOnASmallPhone() = assertHeadsStay(width = 360)

    @Test
    fun theHeadStaysOnAPhone() = assertHeadsStay(width = PHONE_WIDTH)

    @Test
    fun theHeadStaysOnAPhoneWithLargerText() = assertHeadsStay(width = PHONE_WIDTH, fontScale = 1.3f)

    @Test
    fun theHeadStaysOnAPhoneWithTheLargestText() = assertHeadsStay(width = PHONE_WIDTH, fontScale = 2f)

    @Test
    fun theHeadStaysOnATablet() = assertHeadsStay(width = 840)

    private companion object {
        const val PHONE_WIDTH = 412
        const val WINDOW_HEIGHT = 900
        const val LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-000000000001"
        const val TOLERANCE = 0.5f
    }
}
