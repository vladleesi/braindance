// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.events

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
import kotlin.test.assertFalse

/**
 * The event page's logo keeps the board's 16:9 frame whatever the image's shape (owner 2026-12-21), and a logo of
 * another shape shows whole inside it. The image comes from memory, at the size each test names. Each test watches the
 * frame for longer than an image from memory takes, so a frame that followed the image would be seen changing.
 */
@OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)
class EventHeroLogoTest {
    @AfterTest
    fun forgetTheLoader() = SingletonImageLoader.reset()

    @Test
    fun aSquareLogoKeepsTheFrame() = assertFrameStays(width = 554, height = 554)

    @Test
    fun aWideLogoKeepsTheFrame() = assertFrameStays(width = 300, height = 100)

    @Test
    fun aTallerLogoKeepsTheFrame() = assertFrameStays(width = 80, height = 160)

    @Test
    fun aSixteenByNineLogoFillsTheFrame() = assertFrameStays(width = 1920, height = 1080)

    private fun assertFrameStays(
        width: Int,
        height: Int,
    ) {
        SingletonImageLoader.setUnsafe(loaderOf(width, height))
        runComposeUiTest {
            setContent {
                BraindanceTheme { EventHeroLogo(LOGO_URL, Modifier.width(FRAME_WIDTH).testTag(LOGO)) }
            }
            var seen = FRAME_RATIO
            val changed =
                runCatching {
                    waitUntil(timeoutMillis = WATCH_MILLIS) {
                        val size = onNodeWithTag(LOGO).fetchSemanticsNode().size
                        seen = size.width.toFloat() / size.height
                        abs(seen - FRAME_RATIO) > TOLERANCE
                    }
                }.isSuccess
            assertFalse(changed, "a $width x $height logo made the frame $seen wide per unit of height, not 16:9")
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
        const val LOGO_URL = "https://images.igdb.com/igdb/image/upload/t_original/el1.webp"
        val FRAME_WIDTH = 200.dp
        const val WATCH_MILLIS = 2_000L
        const val FRAME_RATIO = 16f / 9f

        // The frame is whole pixels high, so its ratio is near 16:9, not equal to it.
        const val TOLERANCE = 0.03f
    }
}
