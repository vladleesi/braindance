// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import kotlin.test.Test
import kotlin.test.assertEquals

class EventTimeRangeTest {
    @Test
    fun aSharedPeriodIsWrittenOnce() {
        assertEquals("4:00 – 8:00 AM", eventTimeRange("4:00 AM", "8:00 AM"))
    }

    @Test
    fun aSharedPeriodWithANarrowNoBreakSpaceIsWrittenOnce() {
        assertEquals("4:00 – 8:00 AM", eventTimeRange("4:00 AM", "8:00 AM"))
    }

    @Test
    fun differentPeriodsKeepBoth() {
        assertEquals("11:00 AM – 2:00 PM", eventTimeRange("11:00 AM", "2:00 PM"))
    }

    @Test
    fun twentyFourHourTimesHaveNothingToShare() {
        assertEquals("19:00 – 20:00", eventTimeRange("19:00", "20:00"))
    }
}
