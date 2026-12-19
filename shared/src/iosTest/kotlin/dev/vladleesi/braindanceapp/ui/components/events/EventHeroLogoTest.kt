// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.events

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import org.jetbrains.skia.Bitmap
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The event page's logo takes its image's own ratio once the image loads, never narrower than a square, as the event
 * cards do, so a logo of another shape shows whole. The image comes from memory, at the size each test names.
 */
@OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)
class EventHeroLogoTest {
    @AfterTest
    fun forgetTheLoader() = SingletonImageLoader.reset()

    @Test
    fun aSquareLogoGetsASquareFrame() = assertFrameRatio(width = 160, height = 160, expected = 1f)

    @Test
    fun aWideLogoGetsItsOwnRatio() = assertFrameRatio(width = 300, height = 100, expected = 3f)

    @Test
    fun aTallerLogoFitsInsideASquare() = assertFrameRatio(width = 80, height = 160, expected = 1f)

    @Test
    fun aSixteenByNineLogoKeepsTheFrame() = assertFrameRatio(width = 284, height = 160, expected = 284f / 160f)

    private fun assertFrameRatio(
        width: Int,
        height: Int,
        expected: Float,
    ) {
        SingletonImageLoader.setUnsafe(loaderOf(width, height))
        runComposeUiTest {
            setContent {
                BraindanceTheme { EventHeroLogo(LOGO_URL, Modifier.width(FRAME_WIDTH).testTag(LOGO)) }
            }
            var seen = 0f
            val settled =
                runCatching {
                    waitUntil(timeoutMillis = LOAD_TIMEOUT_MILLIS) {
                        val size = onNodeWithTag(LOGO).fetchSemanticsNode().size
                        seen = size.width.toFloat() / size.height
                        abs(seen - expected) <= TOLERANCE
                    }
                }.isSuccess
            assertTrue(settled, "a $width x $height logo's frame is $seen wide per unit of height, not $expected")
        }
    }

    // Answers every request with a blank image of the given size.
    private fun loaderOf(
        width: Int,
        height: Int,
    ): ImageLoader =
        ImageLoader
            .Builder(PlatformContext.INSTANCE)
            .components {
                add(
                    object : Interceptor {
                        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                            val bitmap = Bitmap().apply { allocN32Pixels(width, height) }
                            return SuccessResult(bitmap.asImage(), chain.request, DataSource.MEMORY)
                        }
                    },
                )
            }.build()

    private companion object {
        const val LOGO = "logo"
        const val LOGO_URL = "https://images.igdb.com/igdb/image/upload/t_logo_med/el1.webp"
        val FRAME_WIDTH = 200.dp
        const val LOAD_TIMEOUT_MILLIS = 5_000L

        // The frame is whole pixels high, so its ratio is near the image's, not equal to it.
        const val TOLERANCE = 0.03f
    }
}
