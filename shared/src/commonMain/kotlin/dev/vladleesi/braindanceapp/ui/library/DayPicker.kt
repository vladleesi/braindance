// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate

/**
 * Asks for a day with the system's own date picker, shown while it is in the composition. [onPick] takes the day, and
 * [onDismiss] follows both a pick and a picker closed without one.
 */
@Composable
internal expect fun DayPicker(
    request: DayRequest,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
)
