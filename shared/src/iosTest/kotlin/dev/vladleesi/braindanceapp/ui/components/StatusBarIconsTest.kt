// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A hero's art reaches under the status bar, so its icons are light until the bar over the hero has filled. */
@OptIn(ExperimentalTestApi::class)
class StatusBarIconsTest {
    @Test
    fun aHeroAsksForLightIconsUntilItsBarIsHalfFullAndStopsAskingWhenItLeaves() =
        runComposeUiTest {
            val icons = StatusBarIcons()
            var fadeDistance by mutableFloatStateOf(0f)
            var scrolled by mutableStateOf(0)
            var shown by mutableStateOf(true)
            setContent {
                fadeDistance = with(LocalDensity.current) { Dimens.backTopBarHeightWithInsets.toPx() }
                BraindanceTheme {
                    CompositionLocalProvider(LocalStatusBarIcons provides icons) {
                        if (shown) {
                            HeroTopAppBar(
                                title = "Hades",
                                shareTarget = null,
                                onBack = {},
                                scrolledPx = { scrolled },
                                overPicture = true,
                            )
                        }
                    }
                }
            }
            waitForIdle()
            assertTrue(icons.overDarkArt, "the art is under the status bar at the top of the page")

            scrolled = (fadeDistance * 0.45f).roundToInt()
            waitForIdle()
            assertTrue(icons.overDarkArt, "a bar under half full still shows the art")

            scrolled = (fadeDistance * 0.55f).roundToInt()
            waitForIdle()
            assertFalse(icons.overDarkArt, "a bar over half full shows its own colors")

            scrolled = 0
            waitForIdle()
            assertTrue(icons.overDarkArt, "back at the top, the art shows again")

            shown = false
            waitForIdle()
            assertFalse(icons.overDarkArt, "a hero that left asks for nothing")
        }

    @Test
    fun aHeroThatLeavesDuringATransitionKeepsTheOtherHerosLightIcons() =
        runComposeUiTest {
            val icons = StatusBarIcons()
            var leaving by mutableStateOf(true)
            setContent {
                CompositionLocalProvider(LocalStatusBarIcons provides icons) {
                    if (leaving) LightStatusBarIcons(overDarkArt = true)
                    LightStatusBarIcons(overDarkArt = true)
                }
            }
            waitForIdle()
            assertTrue(icons.overDarkArt)

            leaving = false
            waitForIdle()
            assertTrue(icons.overDarkArt, "the hero still on screen keeps its light icons")
        }
}
