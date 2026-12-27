// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import kotlinx.datetime.TimeZone
import kotlin.test.Test

/** The daylight saving days of an added date, with the named time zones of iOS. */
class AddedDateDaylightSavingTest {
    @Test
    fun anAddedDateFollowsTheOffsetOfItsSideOfAChangeOfClocks() {
        assertDaylightSavingDays(TimeZone.of("America/New_York"), TimeZone.of("Australia/Sydney"))
    }
}
