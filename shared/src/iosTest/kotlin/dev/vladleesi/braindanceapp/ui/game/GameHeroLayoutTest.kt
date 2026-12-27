// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.config.AppEndpoints
import dev.vladleesi.braindanceapp.data.config.LocalAppEndpoints
import dev.vladleesi.braindanceapp.navigation.ShareTarget
import dev.vladleesi.braindanceapp.ui.components.HeroTopAppBar
import dev.vladleesi.braindanceapp.ui.components.LocalShareSheet
import dev.vladleesi.braindanceapp.ui.components.ShareSheet
import dev.vladleesi.braindanceapp.ui.library.ScreenHarness
import dev.vladleesi.braindanceapp.ui.style.hero
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The hero's title lines and its top bar's circles, as the design's boards draw them. */
@OptIn(ExperimentalTestApi::class)
class GameHeroLayoutTest {
    private fun details(name: String) =
        GameDetails(
            id = 1,
            name = name,
            summary = "",
            storyline = "",
            coverImageUrl = "",
            backdrop = null,
            releaseDate = null,
            platforms = emptyList(),
            stores = emptyList(),
            genres = emptyList(),
        )

    private val supportedShareSheet =
        object : ShareSheet {
            override fun isSupported(): Boolean = true

            override fun share(text: String) = Unit
        }

    private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    /** How many lines the title takes in a hero [width] dp wide, which leaves the title a narrow column on a phone. */
    private fun ComposeUiTest.titleLines(
        name: String,
        expanded: Boolean,
        width: Int,
    ): Int {
        with(ScreenHarness()) {
            show {
                Box(Modifier.width(width.dp)) {
                    GameDetailsHero(details(name), expanded, libraryActions = {}, onGenreClick = null)
                }
            }
        }
        waitForIdle()
        val results = mutableListOf<TextLayoutResult>()
        onNode(heading)
            .fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action
            ?.invoke(results)
        return results.single().lineCount
    }

    private val forty = "Uncharted: Legacy of Thieves Collections"
    private val long = "The Lord of the Rings: The Battle for Middle-earth II - The Rise of the Witch-king, Complete"

    @Test
    fun aPhoneTitleOfFortyCharactersOrFewerIsCutAtThreeLines() =
        runComposeUiTest {
            assertEquals(40, forty.length)
            assertEquals(3, titleLines(forty, expanded = false, width = 300))
        }

    @Test
    fun aPhoneTitleOverFortyCharactersGetsFiveLines() =
        runComposeUiTest {
            assertTrue(long.length > 40)
            assertEquals(5, titleLines(long, expanded = false, width = 300))
        }

    @Test
    fun aTabletTitleIsCutAtThreeLinesWhateverItsLength() =
        runComposeUiTest {
            val huge = "$long $long $long"
            assertEquals(3, titleLines(huge, expanded = true, width = 700))
        }

    @Test
    fun theTopBarsCirclesAre44dpInsideA48dpTargetSixteenFromTheSides() =
        runComposeUiTest {
            with(ScreenHarness()) {
                show {
                    CompositionLocalProvider(
                        LocalAppEndpoints provides
                            AppEndpoints("https://api.test", "https://app.test", "", staging = false),
                        LocalShareSheet provides supportedShareSheet,
                    ) {
                        Box(Modifier.size(390.dp, 120.dp).background(hero).testTag("bar")) {
                            HeroTopAppBar(
                                title = "",
                                shareTarget = ShareTarget.Game(id = 1, name = "Hades"),
                                onBack = {},
                                scrolledPx = { 0 },
                                circleButtons = true,
                            )
                        }
                    }
                }
            }
            waitForIdle()
            val backNode = onNodeWithContentDescription("Back").fetchSemanticsNode()
            val shareNode = onNodeWithContentDescription("Share Hades").fetchSemanticsNode()

            fun Float.dp() = with(density) { toDp().value }
            val summary =
                "back ${backNode.boundsInRoot} touch ${backNode.touchBoundsInRoot}; " +
                    "share ${shareNode.boundsInRoot} touch ${shareNode.touchBoundsInRoot}"
            assertEquals(
                listOf(48f, 48f),
                listOf(backNode.touchBoundsInRoot.height.dp(), backNode.touchBoundsInRoot.width.dp()),
                summary,
            )
            assertEquals(
                listOf(44f, 44f),
                listOf(backNode.boundsInRoot.height.dp(), backNode.boundsInRoot.width.dp()),
                summary,
            )
            assertEquals(16f, backNode.boundsInRoot.left.dp(), summary)
            assertEquals(390f - 16f, shareNode.boundsInRoot.right.dp(), summary)
            val back = onNodeWithContentDescription("Back").getBoundsInRoot()
            // Over Ink, the circle is the lighter fill: 44 dp wide, so 2 dp inside the target on each side.
            val image = onNodeWithTag("bar").captureToImage().toPixelMap()
            val middle = with(density) { (back.top + (back.bottom - back.top) / 2).toPx() }.toInt()

            fun pixelAt(dp: Float) = image[with(density) { dp.dp.toPx() }.toInt(), middle]
            assertEquals(pixelAt(5f), pixelAt(15f), "2 dp left of the circle is still Ink")
            assertTrue(pixelAt(17f) != pixelAt(15f), "the circle starts at 16 dp")
            val column = with(density) { 38.dp.toPx() }.toInt()

            fun pixelDown(dp: Float) = image[column, with(density) { dp.dp.toPx() }.toInt()]
            assertEquals(pixelAt(5f), pixelDown(11f), "12 dp from the top the circle has not begun")
            assertTrue(pixelDown(13f) != pixelDown(11f), "the circle begins 12 dp from the top")
        }
}
