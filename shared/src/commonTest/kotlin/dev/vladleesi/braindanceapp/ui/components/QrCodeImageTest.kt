// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.utils.QrCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QrCodeImageTest {
    @Test
    fun aSmallCodeStillGetsTheMinimumWidth() {
        assertEquals(240.dp, qrCodeWidth(21))
    }

    @Test
    fun aDenserCodeGetsMoreRoomSoItsModulesStayAtLeastFiveDp() {
        for (modules in listOf(37, 45, 49, 53, 57)) {
            val width = qrCodeWidth(modules)
            assertTrue(width / (modules + 8) >= 5.dp || width == 320.dp, "$modules modules in $width")
        }
        assertEquals(285.dp, qrCodeWidth(49))
    }

    @Test
    fun theWidthNeverPassesTheMaximum() {
        assertEquals(320.dp, qrCodeWidth(177))
    }

    @Test
    fun theLinkTheBackendSendsFitsTheRange() {
        val link =
            "otpauth://totp/Braindance%3Ayou%40example.com?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP" +
                "&issuer=Braindance&algorithm=SHA1&digits=6&period=30"
        val width = qrCodeWidth(QrCode.encode(link).size)
        assertTrue(width in 240.dp..320.dp, "$width")
    }
}
