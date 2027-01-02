// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The hero's editions (a radio group of pills) and its strap line. */
@OptIn(ExperimentalTestApi::class)
class HeroEditionsTest {
    private val options =
        listOf(
            VersionOption(1, null, GameKind.GAME),
            VersionOption(2, "Deluxe Edition", GameKind.EDITION),
            VersionOption(3, "The Final Draft", GameKind.UPDATE),
            VersionOption(4, "Collector's Edition", GameKind.EDITION),
            VersionOption(5, "Anniversary Update", GameKind.UPDATE),
            VersionOption(6, "Game of the Year Edition", GameKind.EDITION),
        )

    private val radios =
        SemanticsMatcher("a radio") { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton }

    private fun ComposeUiTest.editions(
        selectedId: Int,
        compact: Boolean,
        picked: MutableList<Int> = mutableListOf(),
    ) {
        setContent {
            BraindanceTheme { HeroEditions(VersionSelector(options, selectedId), compact, onSelect = { picked += it }) }
        }
        waitForIdle()
    }

    @Test
    fun aPhoneShowsTwoPillsAndMoreAWideRowFourAndTheChosenOneIsAlwaysAmongThem() =
        runComposeUiTest {
            editions(selectedId = 5, compact = true)
            assertEquals(2, onAllNodes(radios).fetchSemanticsNodes().size)
            onNodeWithContentDescription("Anniversary Update, Update").assertExists()
            onNodeWithText("+4 more").assertExists()
        }

    @Test
    fun aWideRowShowsFour() =
        runComposeUiTest {
            editions(selectedId = 1, compact = false)
            assertEquals(4, onAllNodes(radios).fetchSemanticsNodes().size)
            onNodeWithText("+2 more").assertExists()
        }

    @Test
    fun theChosenPillCannotBePressedAgainAndAnotherOpensItsVersion() =
        runComposeUiTest {
            val picked = mutableListOf<Int>()
            editions(selectedId = 1, compact = false, picked = picked)
            onNodeWithContentDescription("Base game").performClick()
            onNodeWithContentDescription("Deluxe Edition").performClick()
            assertEquals(listOf(2), picked)
        }

    @Test
    fun anUpdateSaysItsKindAfterItsNameAndAPlainEditionSaysNothing() =
        runComposeUiTest {
            editions(selectedId = 1, compact = false)
            onNodeWithContentDescription("The Final Draft, Update").assertExists()
            assertEquals(0, onAllNodes(hasContentDescription("Deluxe Edition, Edition")).fetchSemanticsNodes().size)
        }

    @Test
    fun morePillOpensTheRestInPlaceAndShowLessIsLast() =
        runComposeUiTest {
            editions(selectedId = 1, compact = true)
            onNodeWithText("+4 more").performClick()
            waitForIdle()
            assertEquals(6, onAllNodes(radios).fetchSemanticsNodes().size)
            onNodeWithText("Show less").performClick()
            waitForIdle()
            assertEquals(2, onAllNodes(radios).fetchSemanticsNodes().size)
            assertTrue(
                onAllNodes(hasContentDescription("Show 4 more editions and updates")).fetchSemanticsNodes().isEmpty(),
            )
        }

    @Test
    fun theStrapLineSaysASentenceAndShowsNothingForNeitherPart() =
        runComposeUiTest {
            setContent {
                BraindanceTheme {
                    Column {
                        StrapLine("Oct 29, 2026", "S-Game")
                        StrapLine("Nov 4, 2026", null)
                        StrapLine(null, "Northwind")
                        StrapLine(null, null)
                    }
                }
            }
            waitForIdle()
            onNodeWithContentDescription("Released Oct 29, 2026, developed by S-Game.").assertExists()
            onNodeWithContentDescription("Released Nov 4, 2026.").assertExists()
            onNodeWithContentDescription("Developed by Northwind.").assertExists()
        }

    @Test
    fun twoPillsOfOneNameShowTheirYearAndAUniqueNameShowsNone() =
        runComposeUiTest {
            val twins =
                listOf(
                    VersionOption(1, null, GameKind.GAME),
                    VersionOption(2, "Deluxe Edition", GameKind.EDITION, year = 2023),
                    VersionOption(3, "Deluxe Edition", GameKind.EDITION, year = 2024),
                    VersionOption(4, "The Final Draft", GameKind.UPDATE, year = 2025),
                )
            setContent { BraindanceTheme { HeroEditions(VersionSelector(twins, 1), compact = false, onSelect = {}) } }
            waitForIdle()
            onNodeWithContentDescription("Deluxe Edition, 2023").assertExists()
            onNodeWithContentDescription("Deluxe Edition, 2024").assertExists()
            onNodeWithContentDescription("The Final Draft, Update").assertExists()
        }

    @Test
    fun aPhonesPillsAre40dpAndATabletsAre36dp() =
        runComposeUiTest {
            var compact by mutableStateOf(true)
            setContent {
                BraindanceTheme { HeroEditions(VersionSelector(options.take(3), 1), compact = compact, onSelect = {}) }
            }
            waitForIdle()
            val phone = onNodeWithContentDescription("Base game").fetchSemanticsNode().size.height
            compact = false
            waitForIdle()
            val tablet = onNodeWithContentDescription("Base game").fetchSemanticsNode().size.height
            assertEquals(40, with(density) { phone.toDp().value.toInt() })
            assertEquals(36, with(density) { tablet.toDp().value.toInt() })
        }

    @Test
    fun withoutAPictureTheHeroStandsOnThePagesOwnColor() =
        runComposeUiTest {
            setContent {
                BraindanceTheme(darkTheme = false) {
                    Box(Modifier.size(390.dp, 760.dp).background(Color.White).testTag("hero")) {
                        GameDetailsHero(
                            details = lightHeroDetails,
                            expanded = false,
                            libraryActions = {},
                            onGenreClick = null,
                        )
                    }
                }
            }
            waitForIdle()
            val image = onNodeWithTag("hero").captureToImage().toPixelMap()
            // Beside and under the content, the page behind the hero shows through, here white.
            for ((x, y) in listOf(10 to 20, 385 to 20, 385 to 235, 10 to 300)) {
                val pixel = image[x, y]
                assertEquals(Color.White, pixel.copy(alpha = 1f), "pixel $x,$y is not the page's own color")
            }
        }

    private val lightHeroDetails =
        GameDetails(
            id = 1,
            name = "Phantom Blade Zero",
            summary = "",
            storyline = "",
            coverImageUrl = "",
            backdrop = null,
            releaseDate = "Oct 29, 2026",
            platforms = emptyList(),
            platformNames = listOf("PC"),
            developer = "S-Game",
            stores = emptyList(),
            genres = emptyList(),
        )
}
