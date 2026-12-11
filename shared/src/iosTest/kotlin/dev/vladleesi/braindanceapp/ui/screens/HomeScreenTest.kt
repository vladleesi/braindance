// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.screens

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.data.api.remote.GamerPowerRemote
import dev.vladleesi.braindanceapp.data.api.remote.GamesRemote
import dev.vladleesi.braindanceapp.data.repository.GamerPowerRepo
import dev.vladleesi.braindanceapp.data.repository.HomeRepo
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.NavigationState
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.viewmodels.HomeViewModel
import dev.vladleesi.braindanceapp.ui.viewmodels.SectionState
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/** Home on a phone: the order and states of its shelves, and where each link leads. */
@OptIn(ExperimentalTestApi::class)
class HomeScreenTest {
    // Noon on December 10, 2026 in UTC, which is Thursday: the 11th is Friday and the 12th Saturday.
    private val now = Instant.parse("2026-12-10T12:00:00Z")
    private val clock =
        object : Clock {
            override fun now(): Instant = this@HomeScreenTest.now
        }

    private val navigator =
        Navigator(
            NavigationState(
                startRoute = BottomBarRoute.HomeRoute,
                topLevelRoute = mutableStateOf(BottomBarRoute.HomeRoute),
                backStacks = BottomBarRoute.routes.associateWith { NavBackStack<NavKey>(it) },
            ),
        )

    private fun releaseSeconds(dayOfMonth: Int) =
        LocalDate(2026, 12, dayOfMonth).atStartOfDayIn(TimeZone.UTC).epochSeconds

    private fun viewModel(weekJson: String): HomeViewModel {
        val client =
            mockBackendClient(Dispatchers.Default) { request ->
                respondJson(
                    when (request.url.encodedPath) {
                        "/v1/games/trending" -> """[{"id":1,"name":"Trend One","reason":"showcased"}]"""
                        "/v1/games/this-week" -> weekJson
                        "/v1/games/anticipated" -> """[{"id":2,"name":"Anticipated One"}]"""
                        "/v1/giveaways" -> """[{"id":3,"title":"Giveaway One"}]"""
                        else -> "[]"
                    },
                )
            }
        return HomeViewModel(
            HomeRepo(GamesRemote(client)),
            GamerPowerRepo(GamerPowerRemote(client)),
            clock = clock,
            zone = { TimeZone.UTC },
        )
    }

    private fun fullWeekJson() =
        """[{"id":7,"name":"Today Game","first_release_date":${releaseSeconds(10)}},""" +
            """{"id":8,"name":"Tomorrow Game","first_release_date":${releaseSeconds(11)}},""" +
            """{"id":10,"name":"Saturday Game","first_release_date":${releaseSeconds(12)}},""" +
            """{"id":11,"name":"Next Week Game","first_release_date":${releaseSeconds(17)}}]"""

    /** Shows Home in a window tall enough to hold every shelf, [fontScale] times the usual text size. */
    private fun ComposeUiTest.showHome(
        viewModel: HomeViewModel,
        fontScale: Float = 1f,
    ) {
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalNavigator provides navigator,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                BraindanceTheme {
                    HomeScreen(Modifier.requiredSize(width = PHONE_WIDTH.dp, height = TALL_WINDOW.dp), viewModel)
                }
            }
        }
        waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
            viewModel.releasingThisWeek.value !is SectionState.Loading &&
                onAllNodesWithText("Anticipated One", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
                onAllNodesWithText("Giveaway One", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun ComposeUiTest.top(title: String) = onNodeWithText(title).getUnclippedBoundsInRoot().top

    @Test
    fun theShelvesFollowTheHomeOrderAndTheWeekShowsOnlyThisWeeksGames() =
        runComposeUiTest {
            showHome(viewModel(fullWeekJson()))

            val titles =
                listOf(
                    "Popular right now",
                    "Releasing this week",
                    "Most anticipated",
                    "Latest Giveaways",
                    "Gaming events",
                )
            val tops = titles.map { top(it) }
            assertEquals(tops.sorted(), tops, "shelves in order: $titles at $tops")
            assertEquals(tops.toSet().size, tops.size)
            // Six days after the 10th is the 16th, so the game of the 17th is next week's.
            onNodeWithText("Today Game").assertExists()
            onNodeWithText("Saturday Game").assertExists()
            assertTrue(onAllNodesWithText("Next Week Game").fetchSemanticsNodes().isEmpty())
            onNodeWithText("Today").assertExists()
            onNodeWithText("Tomorrow").assertExists()
            onNodeWithText("Saturday").assertExists()
        }

    @Test
    fun aWeekWithoutGamesLeavesItsShelfOutAndKeepsTheOthers() =
        runComposeUiTest {
            showHome(viewModel("[]"))

            assertTrue(onAllNodesWithText("Releasing this week").fetchSemanticsNodes().isEmpty())
            onNodeWithText("Popular right now").assertExists()
            onNodeWithText("Most anticipated").assertExists()
        }

    @Test
    fun aFailedWeekStaysForRetryWhileTheOthersShow() =
        runComposeUiTest {
            // "{}" is not a list of games.
            showHome(viewModel("{}"))

            onNodeWithText("Releasing this week").assertExists()
            onNodeWithText("Most anticipated").assertExists()
        }

    @Test
    fun homeLeavesTheEvergreenShelvesToDiscover() =
        runComposeUiTest {
            showHome(viewModel(fullWeekJson()))

            assertTrue(onAllNodesWithText("Popular of all time").fetchSemanticsNodes().isEmpty())
            assertTrue(onAllNodesWithText("Top games of 2026").fetchSemanticsNodes().isEmpty())
            assertTrue(onAllNodesWithText("Top games of the year").fetchSemanticsNodes().isEmpty())
        }

    @Test
    fun onlyThePopularShelfNumbersItsGames() =
        runComposeUiTest {
            showHome(viewModel(fullWeekJson()))

            // Popular has one game, so "1" shows once, and nothing else on Home is numbered.
            assertEquals(1, onAllNodesWithText("1").fetchSemanticsNodes().size)
            assertFalse(onAllNodesWithText("2").fetchSemanticsNodes().isNotEmpty())
        }

    @Test
    fun viewAllOpensReleases() =
        runComposeUiTest {
            showHome(viewModel(fullWeekJson()))

            onNodeWithContentDescription("View all Releasing this week").performClick()

            assertEquals(BottomBarRoute.ReleasesRoute, navigator.state.topLevelRoute)
        }

    @Test
    fun everyTitleFitsAtPhoneWidthAndDoubleTextSize() =
        runComposeUiTest {
            showHome(viewModel(fullWeekJson()), fontScale = 2f)

            for (title in listOf("Releasing this week", "Most anticipated", "Latest Giveaways")) {
                val layouts = mutableListOf<TextLayoutResult>()
                onNodeWithText(
                    title,
                ).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                assertFalse(layouts.single().hasVisualOverflow, "$title is cut")
            }
        }

    private companion object {
        const val PHONE_WIDTH = 360
        const val TALL_WINDOW = 6_000
        const val TIMEOUT_MILLIS = 10_000L
    }
}
