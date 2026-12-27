// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.utils.formatShortDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format.MonthNames

/** A release date and how exactly it is known. */
data class ReleaseDate(
    val date: LocalDate,
    val precision: ReleasePrecision,
)

private const val MONTHS_PER_QUARTER = 3

/** The date as its precision knows it: "Oct 29, 2026", "Oct 2026", "Q4 2026", or "2026". */
fun ReleaseDate.label(): String =
    when (precision) {
        ReleasePrecision.Day -> date.formatShortDate()
        ReleasePrecision.Month -> "${MonthNames.ENGLISH_ABBREVIATED.names[date.month.ordinal]} ${date.year}"
        ReleasePrecision.Quarter -> "Q${date.month.ordinal / MONTHS_PER_QUARTER + 1} ${date.year}"
        ReleasePrecision.Year -> date.year.toString()
    }
