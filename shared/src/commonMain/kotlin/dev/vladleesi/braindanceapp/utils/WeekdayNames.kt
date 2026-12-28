// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.weekday_friday
import dev.vladleesi.braindanceapp.resources.weekday_monday
import dev.vladleesi.braindanceapp.resources.weekday_saturday
import dev.vladleesi.braindanceapp.resources.weekday_sunday
import dev.vladleesi.braindanceapp.resources.weekday_thursday
import dev.vladleesi.braindanceapp.resources.weekday_tuesday
import dev.vladleesi.braindanceapp.resources.weekday_wednesday
import kotlinx.datetime.DayOfWeek
import org.jetbrains.compose.resources.StringResource

/** The day's name, such as "Friday". */
internal val DayOfWeek.label: StringResource
    get() =
        when (this) {
            DayOfWeek.MONDAY -> Res.string.weekday_monday
            DayOfWeek.TUESDAY -> Res.string.weekday_tuesday
            DayOfWeek.WEDNESDAY -> Res.string.weekday_wednesday
            DayOfWeek.THURSDAY -> Res.string.weekday_thursday
            DayOfWeek.FRIDAY -> Res.string.weekday_friday
            DayOfWeek.SATURDAY -> Res.string.weekday_saturday
            DayOfWeek.SUNDAY -> Res.string.weekday_sunday
        }
