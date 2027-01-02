// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRemote
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRepo
import dev.vladleesi.braindanceapp.navigation.LocalNavigator
import dev.vladleesi.braindanceapp.navigation.NavigationState
import dev.vladleesi.braindanceapp.navigation.Navigator
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.testing.respondJson
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.components.PreviewProjectLinks
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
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

    // Six games out today: four covers and a tile for the other two.
    private fun busyTodayJson() =
        (1..6).joinToString(",", "[", "]") { id ->
            """{"id":${100 + id},"name":"Busy $id","first_release_date":${releaseSeconds(10)}}"""
        }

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
                    HomeScreen(
                        Modifier.requiredSize(width = PHONE_WIDTH.dp, height = TALL_WINDOW.dp),
                        viewModel,
                        PreviewProjectLinks,
                    )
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
                    "Latest giveaways",
                    "Gaming events",
                )
            val tops = titles.map { top(it) }
            assertEquals(tops.sorted(), tops, "shelves in order: $titles at $tops")
            assertEquals(tops.toSet().size, tops.size)
            // Six days after the 10th is the 16th, so the game of the 17th is next week's.
            onNodeWithText("Today Game").assertExists()
            onNodeWithText("Saturday Game").assertExists()
            assertTrue(onAllNodesWithText("Next Week Game").fetchSemanticsNodes().isEmpty())
            // Each day speaks as one sentence, today first.
            val days =
                listOf(
                    "Today, Thursday December 10, 1 game",
                    "Friday December 11, 1 game",
                    "Saturday December 12, 1 game",
                )
            val lefts = days.map { onNodeWithContentDescription(it).getUnclippedBoundsInRoot().left }
            assertEquals(lefts.sorted(), lefts, "days in date order: $days at $lefts")
        }

    @Test
    fun aBusyDayShowsFourCoversAndATileForTheRestThatOpensReleases() =
        runComposeUiTest {
            showHome(viewModel(busyTodayJson()))

            onNodeWithText("Busy 4").assertExists()
            assertTrue(onAllNodesWithText("Busy 5").fetchSemanticsNodes().isEmpty())
            onNodeWithContentDescription("2 more games today").performScrollTo().performClick()

            assertEquals(BottomBarRoute.ReleasesRoute, navigator.state.topLevelRoute)
        }

    @Test
    fun aDaysDateStaysAtTheRowStartWhileItsGamesScrollPast() =
        runComposeUiTest {
            showHome(viewModel(busyTodayJson()))
            val today = onNodeWithContentDescription("Today, Thursday December 10, 6 games")
            val start = today.getUnclippedBoundsInRoot().left

            // A slow drag, so the row stops where the finger does and the day stays partly on screen.
            onNodeWithText("Busy 1").performTouchInput {
                swipeLeft(startX = centerX, endX = centerX - 300f, durationMillis = SLOW_DRAG_MILLIS)
            }
            waitForIdle()

            assertEquals(start, today.getUnclippedBoundsInRoot().left, "the date keeps its place")
            assertTrue(onNodeWithText("Busy 1").getUnclippedBoundsInRoot().left < start, "the covers moved")
        }

    @Test
    fun theWeekEndsWithItsTotalAndOpensTheMostAnticipated() =
        runComposeUiTest {
            showHome(viewModel(fullWeekJson()))

            // The note is the row's last item, past the edge of a phone.
            onNode(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange) and
                    hasAnyDescendant(hasText("Today Game")),
            ).performScrollToIndex(WEEK_END_NOTE_INDEX)
            waitForIdle()
            onNodeWithText("That is all for this week").assertExists()
            onNodeWithText("3 releases through Dec 16.").assertExists()
            onNodeWithText("See most anticipated").performClick()

            assertEquals(
                CompilationRoute(Compilation.Anticipated),
                navigator.state.backStacks
                    .getValue(BottomBarRoute.HomeRoute)
                    .last(),
            )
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

            // Popular has one game, so one shelf card says its place. The banner's covers name theirs themselves.
            assertEquals(
                1,
                onAllNodesWithContentDescription("Number 1", useUnmergedTree = true).fetchSemanticsNodes().size,
            )
        }

    @Test
    fun seeAllOfTheWeekOpensReleases() =
        runComposeUiTest {
            showHome(viewModel(fullWeekJson()))

            onNodeWithContentDescription("See all Releasing this week").performClick()

            assertEquals(BottomBarRoute.ReleasesRoute, navigator.state.topLevelRoute)
        }

    @Test
    fun everyTitleFitsAtPhoneWidthAndDoubleTextSize() =
        runComposeUiTest {
            showHome(viewModel(fullWeekJson()), fontScale = 2f)

            for (title in listOf("Releasing this week", "Most anticipated", "Latest giveaways")) {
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
        const val SLOW_DRAG_MILLIS = 1_500L

        // Three days, then the note.
        const val WEEK_END_NOTE_INDEX = 3
    }
}
