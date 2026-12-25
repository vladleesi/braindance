// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.AppColors
import dev.vladleesi.braindanceapp.ui.style.DarkAppColors
import dev.vladleesi.braindanceapp.ui.style.LightAppColors
import dev.vladleesi.braindanceapp.ui.style.LocalAppColors
import kotlin.test.Test
import kotlin.test.assertEquals

private const val TAG = "placeholder"

// How far a channel may differ from the recorded value. The frames and the gradient are deterministic. This only
// absorbs rounding in the rasterizer, and is smaller than the change of one 16 ms frame at the sampled times.
private const val CHANNEL_TOLERANCE = 1

// Where, across the box, the interior pixels are sampled. A text bar is sampled across 80% of the box's width,
// which the first line of the sample text covers.
private val SAMPLE_FRACTIONS = listOf(0.1f, 0.3f, 0.5f, 0.7f, 0.9f)
private const val TEXT_SPAN = 0.8f
private const val TEXT_SAMPLE_ROW_DIVISOR = 12

private fun row(
    time: Long,
    vararg colors: Int,
) = time to colors

/**
 * The shimmer's look under a frozen clock. The expected pixels are those of the `Modifier.composed` version this
 * replaced, recorded on the iOS simulator, where the test host has a density of 1. The band is in view only between
 * about 500 and 700 ms of each 1500 ms cycle, so the samples at 0, 375, 750 and 1125 ms are the plain control color,
 * the ones at 540, 600 and 660 ms cross the band, and the later ones are other cycles.
 */
@OptIn(ExperimentalTestApi::class)
class ShimmerPlaceholderTest {
    private fun ComposeUiTest.sampleAt(
        expected: List<Pair<Long, IntArray>>,
        sampleRow: (height: Int) -> Int,
        span: Float,
        label: String,
    ) {
        var now = 0L
        for ((time, colors) in expected) {
            mainClock.advanceTimeBy(time - now)
            now = time
            val image = onNodeWithTag(TAG).captureToImage().toPixelMap()
            val y = sampleRow(image.height)
            SAMPLE_FRACTIONS.forEachIndexed { index, fraction ->
                val actual = image[(image.width * fraction * span).toInt(), y].toArgb()
                for (shift in listOf(16, 8, 0)) {
                    val channel = (actual shr shift) and 0xFF
                    val wanted = (colors[index] shr shift) and 0xFF
                    val message = "$label at $time ms, sample $index, channel shift $shift"
                    assertEquals(wanted.toFloat(), channel.toFloat(), CHANNEL_TOLERANCE.toFloat(), message)
                }
            }
        }
    }

    private fun rect(
        colors: AppColors,
        expected: List<Pair<Long, IntArray>>,
        label: String,
    ) = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalAppColors provides colors) {
                Box(Modifier.size(200.dp, 40.dp).testTag(TAG).placeholder(true, RoundedCornerShape(8.dp)))
            }
        }
        sampleAt(expected, sampleRow = { it / 2 }, span = 1f, label = label)
    }

    private fun text(
        colors: AppColors,
        expected: List<Pair<Long, IntArray>>,
        label: String,
    ) = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalAppColors provides colors) {
                val measurer = rememberTextMeasurer()
                val layout =
                    remember {
                        measurer.measure(
                            "Placeholder text that wraps over a few lines in this box",
                            TextStyle(fontSize = 16.sp),
                            constraints = Constraints(maxWidth = 600),
                        )
                    }
                Box(Modifier.size(300.dp, 80.dp).testTag(TAG).textPlaceholder(true) { layout })
            }
        }
        sampleAt(expected, sampleRow = { it / TEXT_SAMPLE_ROW_DIVISOR }, span = TEXT_SPAN, label = label)
    }

    @Test
    fun aShapedPlaceholderFollowsTheClockOnDark() = rect(DarkAppColors, DARK_RECT, "dark rect")

    @Test
    fun aShapedPlaceholderFollowsTheClockOnLight() = rect(LightAppColors, LIGHT_RECT, "light rect")

    @Test
    fun aTextPlaceholderFollowsTheClockOnDark() = text(DarkAppColors, DARK_TEXT, "dark text")

    @Test
    fun aTextPlaceholderFollowsTheClockOnLight() = text(LightAppColors, LIGHT_TEXT, "light text")

    @Test
    fun aThemeChangeRepaintsAPlaceholderThatIsNotMoving() =
        runComposeUiTest {
            var colors by mutableStateOf(DarkAppColors)
            setContent {
                CompositionLocalProvider(LocalAppColors provides colors) {
                    Box(Modifier.size(200.dp, 40.dp).testTag(TAG).placeholder(true, RoundedCornerShape(8.dp)))
                }
            }
            waitForIdle()
            val dark = onNodeWithTag(TAG).captureToImage().toPixelMap()
            assertEquals(DarkAppColors.secondary.toArgb(), dark[dark.width / 2, dark.height / 2].toArgb())
            colors = LightAppColors
            waitForIdle()
            val light = onNodeWithTag(TAG).captureToImage().toPixelMap()
            assertEquals(LightAppColors.secondary.toArgb(), light[light.width / 2, light.height / 2].toArgb())
        }

    private companion object {
        private val DARK_RECT =
            listOf(
                row(0, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
                row(375, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
                row(540, 0x1B202B, 0x222734, 0x282F3D, 0x29303F, 0x232936),
                row(600, 0x1B202B, 0x1B202B, 0x1C212C, 0x222835, 0x29303E),
                row(660, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1F2430),
                row(750, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
                row(1125, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
                row(2160, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1C212D),
                row(3660, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1C212C),
            )

        private val LIGHT_RECT =
            listOf(
                row(0, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
                row(375, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
                row(540, 0xE8EBF1, 0xE6E8EE, 0xE4E6EA, 0xE4E5E9, 0xE6E8ED),
                row(600, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE6E8ED, 0xE4E5EA),
                row(660, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE7E9EF),
                row(750, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
                row(1125, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
                row(2160, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF0),
                row(3660, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
            )

        private val DARK_TEXT =
            listOf(
                row(0, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
                row(375, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
                row(540, 0x1B202B, 0x1F2430, 0x242A37, 0x29303E, 0x2A313F),
                row(600, 0x1B202B, 0x1B202B, 0x1B202B, 0x1D222E, 0x222835),
                row(660, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
                row(750, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
                row(1125, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
                row(2160, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
                row(3660, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B, 0x1B202B),
            )

        private val LIGHT_TEXT =
            listOf(
                row(0, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
                row(375, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
                row(540, 0xE8EBF1, 0xE7E9EF, 0xE5E7EC, 0xE4E5EA, 0xE4E5E9),
                row(600, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE7EAF0, 0xE6E8ED),
                row(660, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
                row(750, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
                row(1125, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
                row(2160, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
                row(3660, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1, 0xE8EBF1),
            )
    }
}
