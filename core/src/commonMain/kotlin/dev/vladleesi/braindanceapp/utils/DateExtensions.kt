// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeComponents
import kotlinx.datetime.format.DayOfWeekNames
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.Padding
import kotlinx.datetime.format.char
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Instant

private const val DAYS_OF_MONTH = 30

// TODO: Add reusable formats
fun Long.formatDate(): String? {
    val format =
        DateTimeComponents.Format {
            monthName(MonthNames.ENGLISH_ABBREVIATED)
            char(' ')
            day()
            char(',')
            char(' ')
            year()
        }

    return runCatching { Instant.fromEpochSeconds(this).format(format) }.getOrNull()
}

/** The UTC year of these Unix seconds, such as a game's first release date, or null when out of range. */
fun Long.utcYearOrNull(): Int? =
    runCatching { Instant.fromEpochSeconds(this).toLocalDateTime(TimeZone.UTC).year }.getOrNull()

/** The UTC date of these Unix seconds, such as a game's first release day, or null when out of range. */
fun Long.utcDateOrNull(): LocalDate? =
    runCatching { Instant.fromEpochSeconds(this).toLocalDateTime(TimeZone.UTC).date }.getOrNull()

/**
 * The days from today to the day a giveaway ends, counted on the calendar in [zone], so a giveaway that ends tomorrow
 * stays one day away from midnight to midnight. Null when the API's date does not parse.
 */
fun String.daysUntilEnd(
    clock: Clock = Clock.System,
    zone: TimeZone = TimeZone.currentSystemDefault(),
): Int? {
    val endDateTime = LocalDateTime.parseOrNull(replace(" ", "T")) ?: return null
    return clock
        .now()
        .toLocalDateTime(zone)
        .date
        .daysUntil(endDateTime.date)
}

/** How long a giveaway still runs, such as "3 days" or "Ends soon", or null when it ends more than a month away. */
fun Int.formatDaysUntilEnd(): String? =
    when {
        this > DAYS_OF_MONTH -> null
        this == DAYS_OF_MONTH -> "1 month"
        this > 1 -> "$this days"
        this == 1 -> "$this day"
        else -> "Ends soon"
    }

private fun LocalDateTime.Companion.parseOrNull(value: String): LocalDateTime? =
    runCatching { parse(value) }.getOrNull()

// A date as "Dec 31, 2026", the way the app writes release dates.
private val ShortDateFormat =
    LocalDate.Format {
        monthName(MonthNames.ENGLISH_ABBREVIATED)
        char(' ')
        day(padding = Padding.NONE)
        chars(", ")
        year()
    }

/** This date as "Dec 31, 2026". */
fun LocalDate.formatShortDate(): String = format(ShortDateFormat)

// A date without its year, as "Dec 31".
private val DayOfYearFormat =
    LocalDate.Format {
        monthName(MonthNames.ENGLISH_ABBREVIATED)
        char(' ')
        day(padding = Padding.NONE)
    }

/** This date as "Dec 31", without its year. */
fun LocalDate.formatMonthDay(): String = format(DayOfYearFormat)

// A date as "December 31", with the month in full.
private val LongMonthDayFormat =
    LocalDate.Format {
        monthName(MonthNames.ENGLISH_FULL)
        char(' ')
        day(padding = Padding.NONE)
    }

private val MonthYearFormat =
    LocalDate.Format {
        monthName(MonthNames.ENGLISH_FULL)
        char(' ')
        year()
    }

/** This date's month as "December 2026". */
fun LocalDate.formatMonthYear(): String = format(MonthYearFormat)

private val ShortWeekdayFormat = LocalDate.Format { dayOfWeek(DayOfWeekNames.ENGLISH_ABBREVIATED) }

/** This date's weekday as "Mon". */
fun LocalDate.formatShortWeekday(): String = format(ShortWeekdayFormat)

private val ShortMonthFormat = LocalDate.Format { monthName(MonthNames.ENGLISH_ABBREVIATED) }

/** This date's month as "Dec". */
fun LocalDate.formatShortMonth(): String = format(ShortMonthFormat)

/** This date as "December 31", with the month in full and without its year. */
fun LocalDate.formatLongMonthDay(): String = format(LongMonthDayFormat)

/**
 * This date as "Dec 14" when it is in [today]'s year, and as "Dec 14, 2026" in any other. Both are days in the
 * device's zone, which the caller applies, so the year rule follows the day the player sees.
 */
fun LocalDate.formatDateOmittingThisYear(today: LocalDate): String =
    if (year == today.year) format(DayOfYearFormat) else formatShortDate()

/**
 * The date of a GamerPower timestamp such as "2026-12-31 23:59:00", or null for "N/A", an empty value, or anything
 * else it cannot read.
 */
fun String.gamerPowerDateOrNull(): LocalDate? = LocalDateTime.parseOrNull(trim().replace(" ", "T"))?.date

/** The calendar day of this moment in [zone]. */
fun Instant.dayIn(zone: TimeZone): LocalDate = toLocalDateTime(zone).date

/** Today in the device's time zone. The clock and the zone are the device's unless a test gives its own. */
fun currentLocalDate(
    clock: Clock = Clock.System,
    zone: TimeZone = TimeZone.currentSystemDefault(),
): LocalDate = clock.todayIn(zone)
