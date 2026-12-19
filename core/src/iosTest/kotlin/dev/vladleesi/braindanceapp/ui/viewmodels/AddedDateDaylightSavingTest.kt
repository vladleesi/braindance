// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import kotlinx.datetime.TimeZone
import kotlin.test.Test

/** The daylight saving days of an added date, with the named time zones of iOS. */
class AddedDateDaylightSavingTest {
    @Test
    fun anAddedDateFollowsTheOffsetOfItsSideOfAChangeOfClocks() {
        assertDaylightSavingDays(TimeZone.of("America/New_York"), TimeZone.of("Australia/Sydney"))
    }
}
