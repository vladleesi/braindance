// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import kotlin.test.Test
import kotlin.test.assertEquals

/** The resend countdown reads the same on Android, iOS, and the web. */
class SecondsClockTest {
    @Test
    fun secondsAreWrittenAsMinutesAndTwoDigitSeconds() {
        assertEquals("0:00", 0.asClock())
        assertEquals("0:07", 7.asClock())
        assertEquals("0:59", 59.asClock())
        assertEquals("1:00", 60.asClock())
        assertEquals("1:05", 65.asClock())
        assertEquals("10:00", 600.asClock())
    }
}
