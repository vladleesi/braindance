// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import kotlinx.datetime.LocalDate

/**
 * What a [DayPicker] asks for. [title] says which date it is. The days run from [earliest] to [latest], and the picker
 * opens on [selected], or on [latest] without one.
 */
internal data class DayRequest(
    val title: String,
    val selected: LocalDate?,
    val earliest: LocalDate,
    val latest: LocalDate,
)
