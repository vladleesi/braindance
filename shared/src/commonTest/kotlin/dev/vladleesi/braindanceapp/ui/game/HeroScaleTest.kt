// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The hero scaling guide's measures and picture rule, as the web's heroPicture.test.ts checks them there. */
class HeroScaleTest {
    @Test
    fun eachWidthClassTakesTheGuidesBandCoverAndTitle() {
        val phone = heroScale(DpSize(390.dp, 844.dp))
        assertEquals(HeroWidthClass.Compact, phone.widthClass)
        assertEquals(240f, phone.band.value, 0.5f)
        assertEquals(112.dp, phone.coverWidth)
        assertEquals(26.sp, phone.titleSize)

        val smallPhone = heroScale(DpSize(320.dp, 640.dp))
        assertEquals(200.dp, smallPhone.band)
        assertEquals(96.dp, smallPhone.coverWidth)
        assertEquals(22.sp, smallPhone.titleSize)

        val upright = heroScale(DpSize(820.dp, 1180.dp))
        assertEquals(HeroWidthClass.Medium, upright.widthClass)
        assertEquals(344.4f, upright.band.value, 0.01f)
        assertEquals(
            listOf(100.dp, 80.dp, 24.dp, 150.dp),
            listOf(upright.over, upright.fade, upright.pad, upright.coverWidth),
        )

        val onItsSide = heroScale(DpSize(1180.dp, 820.dp))
        assertEquals(HeroWidthClass.Expanded, onItsSide.widthClass)
        assertEquals(401.2f, onItsSide.band.value, 0.01f)
        assertEquals(
            listOf(120.dp, 96.dp, 32.dp, 180.dp),
            listOf(onItsSide.over, onItsSide.fade, onItsSide.pad, onItsSide.coverWidth),
        )
        assertFalse(onItsSide.scoresUnderCover)

        val laptop = heroScale(DpSize(1440.dp, 790.dp))
        assertEquals(HeroWidthClass.Large, laptop.widthClass)
        assertEquals(440f, laptop.band.value, 0.1f)
        assertEquals(204.dp, laptop.coverWidth)
        assertTrue(laptop.scoresUnderCover)
    }

    @Test
    fun thePictureIsAsWideAsItsTallBandNeedsAndNeverNarrowerThanTheWindow() {
        // A phone's band with its status bar needs more of a 16:9 picture than the window is wide.
        assertEquals(533.3f, heroPictureWidth(windowWidth = 390.dp, height = 300.dp).value, 0.1f)
        assertEquals(1440.dp, heroPictureWidth(windowWidth = 1440.dp, height = 440.dp))
    }

    @Test
    fun theScreenDecidesThePhoneLayoutAndTheWidthPicksAmongTheWideClasses() {
        // A narrow pane in a wide window still takes the phone's measures, as the rest of its screen does.
        assertEquals(HeroWidthClass.Compact, heroScale(DpSize(1024.dp, 768.dp), compact = true).widthClass)
        assertEquals(HeroWidthClass.Medium, heroScale(DpSize(500.dp, 900.dp), compact = false).widthClass)
    }

    @Test
    fun theBandIsNeverMoreThan58PercentOfTheWindowsHeight() {
        // A phone on its side: 61.5% of 844 would be 300, but 58% of its 390 dp height is 226.2.
        assertEquals(226.2f, heroScale(DpSize(599.dp, 390.dp)).band.value, 0.01f)
        assertEquals(520.dp, heroScale(DpSize(2560.dp, 1440.dp)).band)
    }

    @Test
    fun aPictureSpansTheBandSitsAtTheRightOrShowsNotAtAll() {
        val laptop = placeHeroPicture(Size(1440f, 440f), Size(1920f, 1080f), phone = false, maxWidth = 1920f)
        assertEquals(PictureMode.Full, laptop.mode)
        assertEquals(0f to 1440f, laptop.boxLeft to laptop.boxWidth)

        val wide = placeHeroPicture(Size(2560f, 520f), Size(1920f, 1080f), phone = false, maxWidth = 1920f)
        assertEquals(320f to 1920f, wide.boxLeft to wide.boxWidth)
        assertTrue(wide.fadeLeft && wide.fadeRight)

        // 889 × 500 across 1440 would be enlarged 1.6 times, so it shows as a 16:9 picture at the right.
        val small = placeHeroPicture(Size(1440f, 440f), Size(889f, 500f), phone = false, maxWidth = 1920f)
        assertEquals(PictureMode.Side, small.mode)
        assertEquals(1440f, small.boxLeft + small.boxWidth)
        assertTrue(small.fadeLeft)
        assertFalse(small.fadeRight)

        // A cover's 3:4 keeps under a third in view across the band and is enlarged past 1.5 at 16:9.
        assertEquals(
            PictureMode.None,
            placeHeroPicture(Size(1440f, 440f), Size(320f, 427f), phone = false, maxWidth = 1920f).mode,
        )
        // A phone never gets the side picture.
        assertEquals(
            PictureMode.None,
            placeHeroPicture(Size(390f, 240f), Size(150f, 100f), phone = true, maxWidth = 1920f).mode,
        )
        assertEquals(
            PictureMode.Full,
            placeHeroPicture(Size(390f, 240f), Size(300f, 200f), phone = true, maxWidth = 1920f).mode,
        )
    }

    @Test
    fun theCroppedPictureKeepsItsSubjectInViewAndNeverLeavesAGap() {
        val alignment = HeroPictureAlignment(targetX = 0.6f, targetY = 0.3f)
        // 1440 × 810 drawn in a 1440 × 440 box: its subject, 30% down, goes 30% down the box.
        val tall = alignment.align(IntSize(1440, 810), IntSize(1440, 440), LayoutDirection.Ltr)
        assertEquals(IntOffset(0, -111), tall)
        // A picture far wider than its box is clamped so its right edge never pulls inside the box.
        val wide = alignment.align(IntSize(4000, 440), IntSize(1440, 440), LayoutDirection.Ltr)
        assertEquals(IntOffset(-1136, 0), wide)
        assertTrue(wide.x >= 1440 - 4000)
    }
}
