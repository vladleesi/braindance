// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import kotlin.test.Test
import kotlin.test.assertEquals

class BackdropImageTest {
    private val backdrop = BackdropImage(compactUrl = "med", wideUrl = "big", hdUrl = "720p", fullHdUrl = "1080p")

    @Test
    fun aPictureUpToTheSmallestSizeUsesIt() {
        assertEquals("med", backdrop.urlFor(widthPx = 569))
    }

    @Test
    fun aPictureUpToScreenshotBigUsesIt() {
        assertEquals("big", backdrop.urlFor(widthPx = 570))
        assertEquals("big", backdrop.urlFor(widthPx = 800))
        assertEquals("big", backdrop.urlFor(widthPx = 889))
    }

    @Test
    fun aWiderPictureUses720pUpToItsWidth() {
        assertEquals("720p", backdrop.urlFor(widthPx = 890))
        assertEquals("720p", backdrop.urlFor(widthPx = 1280))
    }

    @Test
    fun largeAndHighDensityScreensUse1080p() {
        assertEquals("1080p", backdrop.urlFor(widthPx = 1281))
        // A 14-inch MacBook's 1512 dp at two pixels per dp.
        assertEquals("1080p", backdrop.urlFor(widthPx = 3024))
    }
}
