// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.user

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.StatusCounts
import dev.vladleesi.braindanceapp.data.profile.ProfileGame
import dev.vladleesi.braindanceapp.data.profile.ProfileHeader
import dev.vladleesi.braindanceapp.data.profile.ProfileList
import dev.vladleesi.braindanceapp.data.profile.ProfileOverview
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.ui.common.PagerMore
import dev.vladleesi.braindanceapp.ui.common.PagerPhase
import dev.vladleesi.braindanceapp.ui.common.PagerState
import dev.vladleesi.braindanceapp.ui.profile.OpenList
import dev.vladleesi.braindanceapp.ui.profile.PublicProfileState
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class UserContentTest {
    private fun <T> pager(items: List<T>) =
        PagerState(LibrarySort.Added, "", null, PagerPhase.Ready, items, items.size, PagerMore.None, false, false)

    private fun ready(
        name: String = "Pixel Moth",
        isOwn: Boolean = false,
    ): PublicProfileState.Ready {
        val game = ProfileGame(1, "Night Fox", null, null, null)
        val overview =
            ProfileOverview(
                header = ProfileHeader("Pixel_Moth", name, "Parry fan.", "March 2026"),
                games = ProfileOverview.Games(StatusCounts(1, 1, 0, 0, 0, 0), listOf(game), emptyList()),
                wishlist = null,
                listCount = 0,
                lists = emptyList<ProfileList>(),
            )
        return PublicProfileState.Ready(
            overview = overview,
            isOwn = isOwn,
            tab = UserSection.Overview,
            status = null,
            games = pager(listOf(game)),
            wishlist = pager(emptyList()),
            lists = pager(emptyList()),
            list = OpenList.None,
        )
    }

    @Test
    fun theOverviewDrawsTheNameAsTextAndTheTabsOfTheSectionsThatAreOn() =
        runComposeUiTest {
            val opened = mutableListOf<UserSection>()
            setContent {
                BraindanceTheme {
                    UserContent(
                        state = ready(name = "<b>Pixel</b> Moth"),
                        route = UserRoute("Pixel_Moth"),
                        onBack = {},
                        onSection = { opened += it },
                        onList = {},
                        onGame = {},
                        onEditProfile = {},
                        onHome = {},
                        onStatus = {},
                        onSort = {},
                        onLoadMore = {},
                        onRetry = {},
                    )
                }
            }

            onNodeWithText("<b>Pixel</b> Moth").assertIsDisplayed()
            onNodeWithText("Night Fox").assertIsDisplayed()
            onNodeWithText("Games", substring = true).performClick()
            assertEquals(listOf(UserSection.Games), opened)
        }

    @Test
    fun theWishlistTabDrawsTheWishlistAndTheGamesTabTheGames() =
        runComposeUiTest {
            val wished = ProfileGame(2, "Glass Harbor", null, null, null)
            val state = ready().copy(wishlist = pager(listOf(wished)).copy(sort = LibrarySort.Name))
            var section by mutableStateOf(UserSection.Wishlist)
            setContent {
                BraindanceTheme {
                    UserContent(
                        state = state,
                        route = UserRoute("Pixel_Moth", section),
                        onBack = {},
                        onSection = {},
                        onList = {},
                        onGame = {},
                        onEditProfile = {},
                        onHome = {},
                        onStatus = {},
                        onSort = {},
                        onLoadMore = {},
                        onRetry = {},
                    )
                }
            }

            onNodeWithText("Glass Harbor").assertExists()
            onNodeWithText("Night Fox").assertDoesNotExist()

            section = UserSection.Games
            onNodeWithText("Night Fox").assertExists()
            onNodeWithText("Glass Harbor").assertDoesNotExist()
        }

    @Test
    fun theOwnersEditProfileIsARoundPencilInTheToolbarAndNotAButtonUnderTheBio() =
        runComposeUiTest {
            var edited = 0
            setContent {
                BraindanceTheme {
                    UserContent(
                        state = ready(isOwn = true),
                        route = UserRoute("Pixel_Moth"),
                        onBack = {},
                        onSection = {},
                        onList = {},
                        onGame = {},
                        onEditProfile = { edited++ },
                        onHome = {},
                        onStatus = {},
                        onSort = {},
                        onLoadMore = {},
                        onRetry = {},
                    )
                }
            }

            onNodeWithText("Edit profile").assertDoesNotExist()
            assertEquals(1, onAllNodesWithContentDescription("Edit profile").fetchSemanticsNodes().size)
            onNodeWithContentDescription("Edit profile").performClick()
            assertEquals(1, edited)
        }

    @Test
    fun someoneElsesProfileHasNoEditProfile() =
        runComposeUiTest {
            setContent {
                BraindanceTheme {
                    UserContent(
                        state = ready(),
                        route = UserRoute("Pixel_Moth"),
                        onBack = {},
                        onSection = {},
                        onList = {},
                        onGame = {},
                        onEditProfile = {},
                        onHome = {},
                        onStatus = {},
                        onSort = {},
                        onLoadMore = {},
                        onRetry = {},
                    )
                }
            }

            assertEquals(0, onAllNodesWithContentDescription("Edit profile").fetchSemanticsNodes().size)
        }

    @Test
    fun aProfileThatIsNotAvailableNamesNobodyAndOffersNoTabs() =
        runComposeUiTest {
            setContent {
                BraindanceTheme {
                    UserContent(
                        state = PublicProfileState.NotAvailable,
                        route = UserRoute("pixel_moth"),
                        onBack = {},
                        onSection = {},
                        onList = {},
                        onGame = {},
                        onEditProfile = {},
                        onHome = {},
                        onStatus = {},
                        onSort = {},
                        onLoadMore = {},
                        onRetry = {},
                    )
                }
            }

            onNodeWithText("This page is not available").assertIsDisplayed()
            onNodeWithText("Pixel_Moth", substring = true, ignoreCase = true).assertDoesNotExist()
            onNodeWithText("Overview").assertDoesNotExist()
        }

    @Test
    fun someoneElsesListIsAPageOfItsOwnWithNoProfileHeaderTabsOrSort() =
        runComposeUiTest {
            val list = ProfileList("l1", "Detective stories", "Slow burns.", 2, LocalDate(2026, 12, 12), emptyList())
            val state = ready().copy(list = OpenList.Shown(list))
            setContent {
                BraindanceTheme {
                    UserContent(
                        state = state,
                        route = UserRoute("Pixel_Moth", UserSection.Lists, "l1"),
                        onBack = {},
                        onSection = {},
                        onList = {},
                        onGame = {},
                        onEditProfile = {},
                        onHome = {},
                        onStatus = {},
                        onSort = {},
                        onLoadMore = {},
                        onRetry = {},
                    )
                }
            }

            onNodeWithText("Detective stories").assertIsDisplayed()
            onNodeWithText("Slow burns.").assertIsDisplayed()
            onNodeWithText("List by Pixel Moth", substring = true).assertIsDisplayed()
            onNodeWithText("Only Pixel Moth can change this list.", substring = true).assertExists()
            onNodeWithText("Overview").assertDoesNotExist()
            onNodeWithText("Sort", substring = true).assertDoesNotExist()
        }

    @Test
    fun theOwnersNameInAListsBylineOpensTheirProfile() =
        runComposeUiTest {
            val list = ProfileList("l1", "Detective stories", null, 2, LocalDate(2026, 12, 12), emptyList())
            val state = ready().copy(list = OpenList.Shown(list))
            val opened = mutableListOf<UserSection>()
            setContent {
                BraindanceTheme {
                    UserContent(
                        state = state,
                        route = UserRoute("Pixel_Moth", UserSection.Lists, "l1"),
                        onBack = {},
                        onSection = { opened += it },
                        onList = {},
                        onGame = {},
                        onEditProfile = {},
                        onHome = {},
                        onStatus = {},
                        onSort = {},
                        onLoadMore = {},
                        onRetry = {},
                    )
                }
            }

            // The name is the first words after "List by ", a quarter of the way along the line.
            onNodeWithText(
                "List by Pixel Moth",
                substring = true,
            ).performTouchInput { click(percentOffset(0.22f, 0.5f)) }

            assertEquals(listOf(UserSection.Overview), opened)
        }

    @Test
    fun theLinkIsTheOwnersNameAndNotTheSameLettersEarlierInTheByline() =
        runComposeUiTest {
            val list = ProfileList("l1", "Detective stories", null, 2, LocalDate(2026, 12, 12), emptyList())
            // "L" is also the first letter of "List by", where the first match of the name would put the link.
            val state = ready(name = "L").copy(list = OpenList.Shown(list))
            val opened = mutableListOf<UserSection>()
            setContent {
                BraindanceTheme {
                    UserContent(
                        state = state,
                        route = UserRoute("Pixel_Moth", UserSection.Lists, "l1"),
                        onBack = {},
                        onSection = { opened += it },
                        onList = {},
                        onGame = {},
                        onEditProfile = {},
                        onHome = {},
                        onStatus = {},
                        onSort = {},
                        onLoadMore = {},
                        onRetry = {},
                    )
                }
            }

            val byline = onNodeWithText("List by L", substring = true)
            byline.performTouchInput { click(percentOffset(0.015f, 0.5f)) }
            assertEquals(emptyList(), opened, "the first letter of \"List by\" is no link")
            byline.performTouchInput { click(percentOffset(0.19f, 0.5f)) }
            assertEquals(listOf(UserSection.Overview), opened, "the name is")
        }

    @Test
    fun aListThatIsAllThereSaysNothingOfItsCount() =
        runComposeUiTest {
            val list = ProfileList("l1", "Detective stories", null, 1, LocalDate(2026, 12, 12), emptyList())
            val state = ready().copy(list = OpenList.Shown(list))
            setContent {
                BraindanceTheme {
                    UserContent(
                        state = state,
                        route = UserRoute("Pixel_Moth", UserSection.Lists, "l1"),
                        onBack = {},
                        onSection = {},
                        onList = {},
                        onGame = {},
                        onEditProfile = {},
                        onHome = {},
                        onStatus = {},
                        onSort = {},
                        onLoadMore = {},
                        onRetry = {},
                    )
                }
            }
            onNodeWithText("Showing", substring = true).assertDoesNotExist()
        }
}
