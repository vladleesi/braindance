// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.giveaways

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class GiveawayHeroTest {
    @Test
    fun anActiveGiveawayOpensFromItsActionAndSaysWhenItEndsSoon() =
        runComposeUiTest {
            var opened = 0
            setContent {
                BraindanceTheme {
                    GiveawayHero(
                        id = 1,
                        details = details(GiveawayEnding.EndsOn(date = LocalDate(2026, 11, 18), daysLeft = 1)),
                        expanded = false,
                        onGetGiveaway = { opened++ },
                        onSeeCurrent = {},
                    )
                }
            }

            onNodeWithText("Ends tomorrow").assertExists()
            onNodeWithText("Get giveaway").assertIsEnabled().performClick()
            assertEquals(1, opened)
        }

    @Test
    fun anEndedGiveawaySaysSoAndLeadsToTheCurrentOnesInstead() =
        runComposeUiTest {
            var opened = 0
            var current = 0
            setContent {
                BraindanceTheme {
                    val ended = GiveawayEnding.Ended(date = LocalDate(2026, 11, 10))
                    Column {
                        GiveawayHero(
                            id = 1,
                            details = details(ended),
                            expanded = true,
                            onGetGiveaway = { opened++ },
                            onSeeCurrent = { current++ },
                        )
                        GiveawayFactsCard(
                            ending = ended,
                            claimedCount = 12_500,
                            addedOn = null,
                            platformNames = listOf("PC", "Epic Games Store"),
                        )
                    }
                }
            }

            onNodeWithText("Get giveaway").assertDoesNotExist()
            onNodeWithText("Giveaway ended").assertIsNotEnabled().performClick()
            onNodeWithText("See current giveaways").performClick()
            assertEquals(0 to 1, opened to current)
            // The tag says it is over, and the hero's facts and the card's both name the day it ended.
            onAllNodesWithText("Ended", useUnmergedTree = true).assertCountEquals(3)
            onAllNodesWithText("Nov 10, 2026", useUnmergedTree = true).assertCountEquals(2)
            onNodeWithText("12,500+ players", useUnmergedTree = true).assertExists()
            onNodeWithText("PC, Epic Games Store", useUnmergedTree = true).assertExists()
        }

    @Test
    fun aGiveawayWithoutALinkHasNoAction() =
        runComposeUiTest {
            setContent {
                BraindanceTheme {
                    GiveawayHero(
                        id = 1,
                        details = details(GiveawayEnding.OpenEnded),
                        expanded = false,
                        onGetGiveaway = null,
                        onSeeCurrent = {},
                    )
                }
            }

            onNodeWithText("Get giveaway").assertDoesNotExist()
        }

    private fun details(ending: GiveawayEnding) =
        GiveawayDetails(
            title = "Sample Giveaway",
            imageUrl = "",
            worth = "$4.99",
            type = "Game",
            claimedCount = 12_500,
            platforms = emptyList(),
            platformNames = listOf("PC"),
            description = "",
            claimSteps = emptyList(),
            ending = ending,
            addedOn = null,
            openUrl = "https://example.com",
            sourceUrl = null,
        )
}
