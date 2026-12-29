// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.discover

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.analytics.noAnalytics
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.NavigationState
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.search.GameSearchViewModel
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlin.concurrent.AtomicInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Discover on a phone: the top games and Popular of all time before the features on the way, and where links lead. */
@OptIn(ExperimentalTestApi::class)
class DiscoverScreenTest {
    private val navigator =
        Navigator(
            NavigationState(
                startRoute = BottomBarRoute.HomeRoute,
                topLevelRoute = mutableStateOf(BottomBarRoute.DiscoverRoute),
                backStacks = BottomBarRoute.routes.associateWith { NavBackStack<NavKey>(it) },
            ),
        )

    private val topRequests = AtomicInt(0)
    private val allTimeRequests = AtomicInt(0)
    private val otherRequests = AtomicInt(0)

    private fun discoverViewModel(topOfYearFails: Boolean = false): DiscoverViewModel {
        val client =
            mockBackendClient(Dispatchers.Default) { request ->
                when (request.url.encodedPath) {
                    "/v1/games/top-of-year" -> {
                        topRequests.incrementAndGet()
                        if (topOfYearFails) {
                            respondJson("{}", HttpStatusCode.InternalServerError)
                        } else {
                            respondJson(
                                """{"year":2026,"games":[{"id":5,"name":"Top One"},{"id":6,"name":"Top Two"}]}""",
                            )
                        }
                    }
                    "/v1/games/all-time" -> {
                        allTimeRequests.incrementAndGet()
                        respondJson("""[{"id":9,"name":"Classic One"}]""")
                    }
                    else -> {
                        otherRequests.incrementAndGet()
                        respondJson("[]")
                    }
                }
            }
        return DiscoverViewModel(HomeRepo(GamesRemote(client)))
    }

    private fun ComposeUiTest.showDiscover(
        discoverViewModel: DiscoverViewModel,
        fontScale: Float = 1f,
    ) {
        val searchViewModel =
            GameSearchViewModel(
                GameSearchRepo(GamesRemote(mockBackendClient(Dispatchers.Default) { respondJson("[]") })),
                analytics = noAnalytics,
            )
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalNavigator provides navigator,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                BraindanceTheme {
                    DiscoverScreen(
                        Modifier.requiredSize(width = PHONE_WIDTH.dp, height = TALL_WINDOW.dp),
                        searchViewModel,
                        discoverViewModel = discoverViewModel,
                    )
                }
            }
        }
        waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
            discoverViewModel.allTime.value !is SectionState.Loading &&
                discoverViewModel.topOfYear.value !is SectionState.Loading
        }
    }

    private fun ComposeUiTest.topOf(text: String) = onNodeWithText(text).getUnclippedBoundsInRoot().top

    @Test
    fun theTopGamesComeFirstThenPopularOfAllTimeThenTheFeaturesOnTheWay() =
        runComposeUiTest {
            showDiscover(discoverViewModel())

            val titles =
                listOf("Top games of 2026", "Popular of all time", "What should I play next?", "Explore by genre")
            val tops = titles.map { topOf(it) }
            assertEquals(tops.sorted(), tops, "in order: $titles at $tops")
            assertEquals(tops.toSet().size, tops.size)
            onNodeWithText("Top One").assertExists()
            onNodeWithText("Classic One").assertExists()
        }

    @Test
    fun discoverLeavesPopularRightNowAndMostAnticipatedToHome() =
        runComposeUiTest {
            showDiscover(discoverViewModel())

            assertTrue(onAllNodesWithText("Popular right now").fetchSemanticsNodes().isEmpty())
            assertTrue(onAllNodesWithText("Most anticipated").fetchSemanticsNodes().isEmpty())
            assertEquals(0, otherRequests.value, "nothing but its two routes is asked")
        }

    @Test
    fun onlyTheTopGamesAreNumberedAndTheyHaveNoSeeAll() =
        runComposeUiTest {
            showDiscover(discoverViewModel())

            // Two top games: their places once each, and Popular of all time numbers nothing.
            fun placed(place: Int) =
                onAllNodesWithContentDescription("Number $place", useUnmergedTree = true).fetchSemanticsNodes().size
            assertEquals(listOf(1, 1, 0), listOf(placed(1), placed(2), placed(3)))
            assertTrue(onAllNodesWithContentDescription("See all Top games of 2026").fetchSemanticsNodes().isEmpty())
        }

    @Test
    fun eachRouteIsAskedOnceWhenDiscoverOpens() =
        runComposeUiTest {
            showDiscover(discoverViewModel())

            assertEquals(1, topRequests.value)
            assertEquals(1, allTimeRequests.value)
        }

    @Test
    fun seeAllOfPopularOfAllTimeOpensItsListOnTopOfDiscover() =
        runComposeUiTest {
            showDiscover(discoverViewModel())

            onNodeWithContentDescription("See all Popular of all time").performScrollTo().performClick()

            assertEquals(
                CompilationRoute(Compilation.AllTime),
                navigator.state.backStacks
                    .getValue(BottomBarRoute.DiscoverRoute)
                    .last(),
            )
        }

    @Test
    fun aFailedTopGamesShelfKeepsItsGenericTitleAndOffersRetry() =
        runComposeUiTest {
            showDiscover(discoverViewModel(topOfYearFails = true))

            onNodeWithText("Top games of the year").assertExists()
            assertTrue(onAllNodesWithText("Top games of 2026").fetchSemanticsNodes().isEmpty())
            onNodeWithText("Popular of all time").assertExists()
            assertTrue(onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty())
        }

    @Test
    fun everyTitleFitsAtPhoneWidthAndDoubleTextSize() =
        runComposeUiTest {
            showDiscover(discoverViewModel(), fontScale = 2f)

            for (title in listOf("Top games of 2026", "Popular of all time")) {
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
