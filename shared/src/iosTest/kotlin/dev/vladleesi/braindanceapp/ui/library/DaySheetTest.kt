// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDateComponents
import platform.Foundation.NSTimeZone
import platform.Foundation.defaultTimeZone
import platform.Foundation.resetSystemTimeZone
import platform.Foundation.setDefaultTimeZone
import platform.Foundation.timeZoneForSecondsFromGMT
import platform.UIKit.UIDatePickerMode
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SECONDS_PER_HOUR = 3600

/** The iOS calendar shows the day it was opened on and stores the day tapped, however far the zone is from UTC. */
@OptIn(ExperimentalForeignApi::class)
class DaySheetTest {
    @Test
    fun theDayShownAndPickedIsTheDayStoredAtBothEndsOfTheZones() {
        val before = NSTimeZone.defaultTimeZone
        try {
            listOf(-11, 14).forEach { hours ->
                NSTimeZone.setDefaultTimeZone(NSTimeZone.timeZoneForSecondsFromGMT((hours * SECONDS_PER_HOUR).toLong()))
                val picked = mutableListOf<LocalDate>()
                var closings = 0
                val opened = LocalDate(2026, 3, 1)
                val tapped = LocalDate(2026, 3, 15)
                val sheet =
                    DaySheet(
                        words = DaySheetWords("Cancel", "Done"),
                        request = DayRequest("Started", opened, LocalDate(1970, 1, 1), LocalDate(2026, 12, 31)),
                        onPick = { picked += it },
                        onDismiss = { closings++ },
                    )
                assertEquals(UIDatePickerMode.UIDatePickerModeDate, sheet.picker.datePickerMode)
                assertEquals(opened, sheet.shownDay(), "the day the calendar opens on, at UTC$hours")

                sheet.tap(tapped)
                sheet.done()
                sheet.close()

                assertEquals(listOf(tapped), picked, "at UTC$hours")
                assertEquals(1, closings, "one dismissal however often it is closed")
            }
        } finally {
            NSTimeZone.setDefaultTimeZone(before)
            NSTimeZone.resetSystemTimeZone()
        }
    }

    /** The calendar the picker draws with: its own zone, or the device's when it has none. */
    private fun DaySheet.drawnWith() =
        NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian).also {
            it.timeZone = picker.timeZone ?: NSTimeZone.defaultTimeZone
        }

    private fun DaySheet.shownDay(): LocalDate {
        val units = NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay
        val parts = drawnWith().components(units, fromDate = picker.date)
        return LocalDate(parts.year.toInt(), parts.month.toInt(), parts.day.toInt())
    }

    /** What a tap on a day of the calendar does: that day's midnight in the zone the calendar is drawn in. */
    private fun DaySheet.tap(day: LocalDate) {
        val parts =
            NSDateComponents().apply {
                year = day.year.toLong()
                month = day.month.number.toLong()
                this.day = day.day.toLong()
            }
        picker.date = checkNotNull(drawnWith().dateFromComponents(parts))
    }
}
